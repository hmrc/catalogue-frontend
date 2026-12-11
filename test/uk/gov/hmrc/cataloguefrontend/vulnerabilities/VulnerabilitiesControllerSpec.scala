/*
 * Copyright 2023 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package uk.gov.hmrc.cataloguefrontend.vulnerabilities

import org.jsoup.Jsoup
import org.mockito.ArgumentMatchers.{any, eq => eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import play.api.mvc.MessagesControllerComponents
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.cataloguefrontend.auth.AuthController
import uk.gov.hmrc.cataloguefrontend.connector.{GitHubTeam, TeamsAndRepositoriesConnector, UserManagementConnector}
import uk.gov.hmrc.cataloguefrontend.model.{SlugInfoFlag, TeamName, UserName}
import uk.gov.hmrc.cataloguefrontend.test.{FakeApplicationBuilder, UnitSpec}
import uk.gov.hmrc.cataloguefrontend.users.{Role, User, UserAccess}
import uk.gov.hmrc.cataloguefrontend.vulnerabilities.view.html.{VulnerabilitiesForServicesPage, VulnerabilitiesListPage, VulnerabilitiesTimelinePage}
import uk.gov.hmrc.http.{HeaderCarrier, SessionKeys}
import uk.gov.hmrc.internalauth.client.FrontendAuthComponents

import scala.concurrent.{ExecutionContext, Future}

class VulnerabilitiesControllerSpec extends UnitSpec with MockitoSugar with FakeApplicationBuilder:
  import ExecutionContext.Implicits.global

  private trait Setup:
    val teamsConnector = mock[TeamsAndRepositoriesConnector]
    val userConnector  = mock[UserManagementConnector]
    val vulnerabilitiesConnector = mock[VulnerabilitiesConnector]
    val controller = VulnerabilitiesController(
      app.injector.instanceOf[MessagesControllerComponents],
      app.injector.instanceOf[FrontendAuthComponents],
      vulnerabilitiesConnector,
      app.injector.instanceOf[VulnerabilitiesListPage],
      app.injector.instanceOf[VulnerabilitiesForServicesPage],
      app.injector.instanceOf[VulnerabilitiesTimelinePage],
      teamsConnector,
      userConnector
    )
    val user = User(None, "Test", None, None, "test@example.com", UserName("test.user"), None, None,
      Role("user"), Seq(TeamName("team-a"), TeamName("team-b")),
      UserAccess(false, false, false, false, false, false), false, false)

    setupAuthEndpoint()
    when(teamsConnector.allTeams(any)(using any[HeaderCarrier]))
      .thenReturn(Future.successful(Seq(GitHubTeam(TeamName("team-a"), None, Seq.empty), GitHubTeam(TeamName("team-b"), None, Seq.empty), GitHubTeam(TeamName("PlatOps"), None, Seq.empty))))
    when(vulnerabilitiesConnector.vulnerabilitySummaries(any, any, any, any, any)(using any[HeaderCarrier]))
      .thenReturn(Future.successful(Some(Seq.empty)))

    def request(query: String = "") =
      controller.vulnerabilitiesList(None, None, None, None, None)(
        FakeRequest(GET, s"/vulnerabilities$query").withSession(
          AuthController.SESSION_USERNAME -> "Test.User",
          SessionKeys.authToken -> "Token token"
        )
      )

  "Vulnerabilities list team filter" should {
    "default to the first user team in both the form and the results" in new Setup:
      when(userConnector.getUser(any)(using any[HeaderCarrier]))
        .thenReturn(Future.successful(Some(user)))
      val result = request()
      status(result) shouldBe OK
      val selected = Jsoup.parse(contentAsString(result)).select("#team-filter option[selected]")
      selected.size() shouldBe 1
      selected.attr("value") shouldBe "team-a"
      verify(vulnerabilitiesConnector).vulnerabilitySummaries(
        eqTo(Some(SlugInfoFlag.Latest)), any, any, eqTo(Some(TeamName("team-a"))), any
      )(using any[HeaderCarrier])

    "preserve a supplied team without looking up the user" in new Setup:
      val result = request("?team=team-b")
      status(result) shouldBe OK
      val selected = Jsoup.parse(contentAsString(result)).select("#team-filter option[selected]")
      selected.size() shouldBe 1
      selected.attr("value") shouldBe "team-b"
      verify(vulnerabilitiesConnector).vulnerabilitySummaries(
        eqTo(Some(SlugInfoFlag.Latest)), any, any, eqTo(Some(TeamName("team-b"))), any
      )(using any[HeaderCarrier])
      verify(userConnector, never()).getUser(any)(using any[HeaderCarrier])

    "preserve an explicit All selection without looking up the user" in new Setup:
      val result = request("?team=")
      status(result) shouldBe OK
      val options = Jsoup.parse(contentAsString(result)).select("#team-filter option")
      options.first().attr("value") shouldBe ""
      options.select("option[selected][value!='']").size() shouldBe 0
      verify(vulnerabilitiesConnector).vulnerabilitySummaries(
        eqTo(Some(SlugInfoFlag.Latest)), any, any, eqTo(Option.empty[TeamName]), any
      )(using any[HeaderCarrier])
      verify(userConnector, never()).getUser(any)(using any[HeaderCarrier])

    "default to PlatOps if the user has no teams" in new Setup:
      when(userConnector.getUser(any)(using any[HeaderCarrier]))
        .thenReturn(Future.successful(Some(user.copy(teamNames = Seq.empty))))
      val result = request()
      status(result) shouldBe OK
      val selected = Jsoup.parse(contentAsString(result)).select("#team-filter option[selected]")
      selected.size() shouldBe 1
      selected.attr("value") shouldBe "PlatOps"
      verify(vulnerabilitiesConnector).vulnerabilitySummaries(
        eqTo(Some(SlugInfoFlag.Latest)), any, any, eqTo(Some(TeamName("PlatOps"))), any
      )(using any[HeaderCarrier])

    "default to PlatOps if the user is not found" in new Setup:
      when(userConnector.getUser(any)(using any[HeaderCarrier]))
        .thenReturn(Future.successful(None))
      val result = request()
      status(result) shouldBe OK
      Jsoup.parse(contentAsString(result)).select("#team-filter option[selected]").attr("value") shouldBe "PlatOps"
      verify(vulnerabilitiesConnector).vulnerabilitySummaries(
        eqTo(Some(SlugInfoFlag.Latest)), any, any, eqTo(Some(TeamName("PlatOps"))), any
      )(using any[HeaderCarrier])

    "default to PlatOps if there is no username in the session" in new Setup:
      val result = controller.vulnerabilitiesList(None, None, None, None, None)(
        FakeRequest(GET, "/vulnerabilities").withSession(SessionKeys.authToken -> "Token token")
      )
      status(result) shouldBe OK
      Jsoup.parse(contentAsString(result)).select("#team-filter option[selected]").attr("value") shouldBe "PlatOps"
      verify(vulnerabilitiesConnector).vulnerabilitySummaries(
        eqTo(Some(SlugInfoFlag.Latest)), any, any, eqTo(Some(TeamName("PlatOps"))), any
      )(using any[HeaderCarrier])
      verify(userConnector, never()).getUser(any)(using any[HeaderCarrier])

  }
