// Aplica o tema salvo antes do primeiro paint, para não piscar. Fica num arquivo (e não inline no
// index.html) para a Content-Security-Policy do servidor não precisar liberar scripts inline.
try {
  var t = localStorage.getItem('conciliapay:tema');
  if (t !== 'claro' && t !== 'escuro') t = matchMedia('(prefers-color-scheme: dark)').matches ? 'escuro' : 'claro';
  document.documentElement.dataset.tema = t;
} catch (e) {}
