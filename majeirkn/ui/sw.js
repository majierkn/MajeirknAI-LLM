/* Service worker da Majeirkn AI.
   A interface funciona offline (cache do shell); a API nunca e cacheada. */
var CACHE = "majeirkn-ui-v4";
var SHELL = [
  "./",
  "./index.html",
  "./app.js", "./defaults.js", "./context.js", "./storage.js", "./library.js",
  "./style.css",
  "./manifest.json",
  "./system.txt",
  "./icons/icon-192.png",
  "./icons/icon-512.png"
];

self.addEventListener("install", function (event) {
  event.waitUntil(
    caches.open(CACHE).then(function (cache) {
      return cache.addAll(SHELL.map(path => new Request(path,{cache:"reload"})));
    })
  );
});

self.addEventListener("activate", function (event) {
  event.waitUntil(
    caches.keys().then(function (names) {
      return Promise.all(
        names.map(function (name) {
          if (name.startsWith("majeirkn-ui-") && name !== CACHE) { return caches.delete(name); }
          return undefined;
        })
      );
    }).then(function () { return self.clients.claim(); })
  );
});

function isApi(url) {
  return (
    url.pathname.indexOf("/v1/") === 0 ||
    url.pathname.indexOf("/health") === 0 ||
    url.pathname.indexOf("/props") === 0 ||
    url.pathname.indexOf("/slots") === 0 ||
    url.pathname.indexOf("/tokenize") === 0
  );
}

self.addEventListener("fetch", function (event) {
  var request = event.request;
  if (request.method !== "GET") { return; }  // POST de chat: sempre rede

  var url = new URL(request.url);
  if (isApi(url)) { return; }  // respostas do modelo nunca vem do cache

  if (!SHELL.some(function (asset) {
    return new URL(asset, self.location.href).href === url.href;
  })) { return; }

  event.respondWith(caches.open(CACHE).then(async cache => (await cache.match(request)) || fetch(request)));
});
