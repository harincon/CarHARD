/* CarHARD: tema claro/oscuro y barra lateral. Se carga en <head> para fijar el estado antes de pintar la página. */
(function () {
	'use strict';
	var raiz = document.documentElement;

	function leer(clave) { try { return localStorage.getItem(clave); } catch (e) { return null; } }
	function guardar(clave, valor) { try { localStorage.setItem(clave, valor); } catch (e) { /* sin almacenamiento: no se recuerda */ } }

	var tema = leer('ch-tema');
	if (tema !== 'dark' && tema !== 'light') {
		tema = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
	}
	raiz.setAttribute('data-bs-theme', tema);
	if (leer('ch-sb') === '1') { raiz.classList.add('sb-colapsado'); }

	function etiquetarTema() {
		var oscuro = raiz.getAttribute('data-bs-theme') === 'dark';
		document.querySelectorAll('[data-ch-tema]').forEach(function (b) {
			var texto = oscuro ? 'Cambiar a tema claro' : 'Cambiar a tema oscuro';
			b.setAttribute('aria-label', texto);
			b.setAttribute('title', texto);
		});
	}

	function etiquetarColapso() {
		var colapsado = raiz.classList.contains('sb-colapsado');
		document.querySelectorAll('[data-ch-colapsar]').forEach(function (b) {
			b.setAttribute('aria-expanded', String(!colapsado));
			b.setAttribute('title', colapsado ? 'Expandir menú' : 'Contraer menú');
		});
	}

	/** Marca como activo el enlace del menú cuya ruta es la más parecida a la página actual. */
	function marcarActivo() {
		var ruta = location.pathname;
		var mejor = null;
		var largo = -1;
		document.querySelectorAll('.ch-sb a.ch-item[href]').forEach(function (a) {
			var destino = a.pathname;
			var coincide = ruta === destino || ruta.indexOf(destino + '/') === 0;
			if (coincide && destino.length > largo) { mejor = a; largo = destino.length; }
		});
		if (mejor) { mejor.classList.add('activo'); mejor.setAttribute('aria-current', 'page'); }
	}

	document.addEventListener('DOMContentLoaded', function () {
		etiquetarTema();
		etiquetarColapso();
		marcarActivo();
		document.querySelectorAll('.ch-sb a.ch-item').forEach(function (a) {
			a.setAttribute('title', a.textContent.trim());
		});

		document.addEventListener('click', function (e) {
			var boton = e.target.closest('[data-ch-tema], [data-ch-colapsar], [data-ch-menu], [data-ch-cerrar]');
			if (!boton) { return; }
			if (boton.hasAttribute('data-ch-tema')) {
				var nuevo = raiz.getAttribute('data-bs-theme') === 'dark' ? 'light' : 'dark';
				raiz.setAttribute('data-bs-theme', nuevo);
				guardar('ch-tema', nuevo);
				etiquetarTema();
			} else if (boton.hasAttribute('data-ch-colapsar')) {
				raiz.classList.toggle('sb-colapsado');
				guardar('ch-sb', raiz.classList.contains('sb-colapsado') ? '1' : '0');
				etiquetarColapso();
			} else if (boton.hasAttribute('data-ch-menu')) {
				raiz.classList.toggle('sb-abierto');
			} else {
				raiz.classList.remove('sb-abierto');
			}
		});
		document.addEventListener('keydown', function (e) {
			if (e.key === 'Escape') { raiz.classList.remove('sb-abierto'); }
		});
	});
})();
