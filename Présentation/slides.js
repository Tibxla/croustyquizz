const slides = [...document.querySelectorAll('.slide')];
const previous = document.querySelector('#precedente');
const next = document.querySelector('#suivante');
const fullscreen = document.querySelector('#plein');
const position = document.querySelector('#position');
let current = -1;

function resize() {
  const controlsHeight = document.fullscreenElement ? 0 : 54;
  const scale = Math.min(innerWidth / 1280, (innerHeight - controlsHeight) / 720);
  document.documentElement.style.setProperty('--zoom', Math.max(0.1, scale));
}

function display() {
  const index = slides.findIndex(slide => '#' + slide.id === location.hash);
  const target = Math.max(index, 0);
  if (target === current) return;
  const old = slides[current];
  old?.classList.remove('active');
  const oldFilm = old?.querySelector('video');
  if (oldFilm) {
    oldFilm.pause();
    oldFilm.classList.remove('en-lecture');
  }
  current = target;
  slides[current].classList.add('active');
  position.textContent = (current + 1) + ' / ' + slides.length;
  previous.disabled = current === 0;
  next.disabled = current === slides.length - 1;
  window.scrollTo(0, 0);
}

function move(index) {
  if (slides[index]) location.hash = slides[index].id;
}

previous.addEventListener('click', () => move(current - 1));
next.addEventListener('click', () => move(current + 1));
fullscreen.hidden = !document.fullscreenEnabled;
fullscreen.addEventListener('click', async () => {
  try {
    if (document.fullscreenElement) await document.exitFullscreen();
    else await document.documentElement.requestFullscreen();
  } catch {
    fullscreen.hidden = true;
  }
});
document.addEventListener('fullscreenchange', () => {
  fullscreen.textContent = document.fullscreenElement ? 'Quitter le plein écran' : 'Plein écran';
  resize();
});
for (const film of document.querySelectorAll('video')) {
  film.addEventListener('play', () => film.classList.add('en-lecture'));
  film.addEventListener('ended', () => {
    film.classList.remove('en-lecture');
    if (slides[current].contains(film)) next.focus({preventScroll: true});
  });
}
window.addEventListener('resize', resize);
window.addEventListener('hashchange', display);
document.addEventListener('keydown', event => {
  if (event.defaultPrevented || event.altKey || event.ctrlKey || event.metaKey || event.target.closest('video')) return;
  const targets = {ArrowRight: current + 1, PageDown: current + 1, ArrowLeft: current - 1, PageUp: current - 1, Home: 0, End: slides.length - 1};
  if (!(event.key in targets)) return;
  event.preventDefault();
  move(targets[event.key]);
});
document.body.classList.add('mode-diapo');
document.querySelector('#commandes').hidden = false;
resize();
display();
