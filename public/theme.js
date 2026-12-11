(() => {
  const storedTheme = window.localStorage.getItem('catalogue-theme');
  document.documentElement.dataset.theme = storedTheme || 'light';
})();

document.addEventListener('DOMContentLoaded', () => {
  const themeToggle = document.getElementById('theme-toggle');
  if (!themeToggle) {
    return;
  }

  const updateThemeToggle = (theme) => {
    const darkModeEnabled = theme === 'dark';
    const label = darkModeEnabled ? 'Switch to light mode' : 'Switch to dark mode';
    const icon = themeToggle.querySelector('.theme-toggle-icon');

    themeToggle.setAttribute('aria-label', label);
    themeToggle.setAttribute('aria-pressed', darkModeEnabled.toString());
    themeToggle.querySelector('.theme-toggle-label').textContent = label;
    icon.classList.toggle('bi-moon-fill', !darkModeEnabled);
    icon.classList.toggle('bi-sun-fill', darkModeEnabled);
  };

  updateThemeToggle(document.documentElement.dataset.theme);
  themeToggle.addEventListener('click', () => {
    const theme = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
    document.documentElement.dataset.theme = theme;
    window.localStorage.setItem('catalogue-theme', theme);
    updateThemeToggle(theme);
  });
});
