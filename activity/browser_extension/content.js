// Solo metadatos visibles y estado del reproductor. No lee historial, cookies ni credenciales.
(() => {
  const text = selector => document.querySelector(selector)?.textContent?.trim() || '';
  function sample() {
    if (document.querySelector('.ad-showing')) return; // Windows seguirá mostrando el anuncio real.
    const media = document.querySelector('video, audio');
    const metadata = navigator.mediaSession?.metadata;
    let title = metadata?.title || text('ytd-watch-metadata h1') || text('ytmusic-player-bar .title') || text('[data-testid="context-item-info-title"]');
    if (!title) return;
    let artist = metadata?.artist || text('#owner #channel-name') || text('ytmusic-player-bar .byline') || text('[data-testid="context-item-info-artist"]');
    let artwork = metadata?.artwork?.at(-1)?.src || '';
    try {if(!new Set(['i.ytimg.com','i.scdn.co','mosaic.scdn.co','lh3.googleusercontent.com']).has(new URL(artwork).hostname))artwork='';}catch {artwork='';}
    const videoId = new URL(location.href).searchParams.get('v');
    if (!artwork && videoId && /^[A-Za-z0-9_-]{11}$/.test(videoId)) artwork = `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`;
    if (!artwork) artwork = document.querySelector('[data-testid="now-playing-widget"] img')?.src || '';
    const state = media ? (media.ended ? 'stopped' : media.paused ? 'paused' : 'playing') : navigator.mediaSession?.playbackState === 'playing' ? 'playing' : 'paused';
    const genre = document.querySelector('meta[itemprop="genre"]')?.content || '';
    const url = location.origin + location.pathname;
    chrome.runtime.sendMessage({type:'BMO_MEDIA',media:{url,title:title.slice(0,500),artist:artist.slice(0,300),artwork,genre,state}},()=>void chrome.runtime.lastError);
  }
  setInterval(sample,1000);sample();
})();
