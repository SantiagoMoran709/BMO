"""Complemento del navegador: orígenes concretos, metadatos acotados, sin cookies."""
from urllib.parse import urlparse
ALLOWED={'www.youtube.com','youtube.com','music.youtube.com','open.spotify.com'}
ART={'i.ytimg.com','i.scdn.co','mosaic.scdn.co','lh3.googleusercontent.com'}
def validate(value):
    if not isinstance(value,dict):raise ValueError()
    url=urlparse(value.get('url',''))
    if url.scheme!='https' or url.hostname not in ALLOWED or url.username or url.port not in (None,443):raise ValueError()
    result={}
    for key,limit in [('title',500),('artist',300),('artwork',2000)]:
        text=value.get(key,'')
        if not isinstance(text,str) or len(text)>limit:raise ValueError()
        result[key]=text
    art=urlparse(result['artwork'])
    if result['artwork'] and (art.scheme!='https' or art.hostname not in ART or art.username or art.port not in (None,443)):raise ValueError()
    music=url.hostname in ('music.youtube.com','open.spotify.com') or value.get('genre')=='Music'
    result['kind']='music' if music else 'video'
    result['platform']='Spotify Web' if url.hostname=='open.spotify.com' else 'YouTube Music' if url.hostname=='music.youtube.com' else 'YouTube'
    result['state']=value.get('state')
    if result['state'] not in ('playing','paused','stopped'):raise ValueError()
    return result
