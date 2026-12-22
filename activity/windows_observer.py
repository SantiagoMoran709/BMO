"""Observador privado GSMTC + procesos + WASAPI. stdout es NDJSON, no registro en disco."""
import asyncio
import base64
from datetime import datetime,timezone
import hashlib
import json
import os
from pathlib import Path
import sys
import threading
import time
import psutil

ROOT=Path(__file__).resolve().parents[1];sys.path.insert(0,str(ROOT))
from activity.artwork import normalize,download
from activity.audio_features import Loopback
from activity.telemetry import Telemetry,editor
from server.context_signals import foreground_process,PROGRAMMING,GAMES

class Observer:
    def __init__(self):
        self.output_lock=threading.Lock();self.sessions=[];self.handlers=[];self.props={};self.dirty=set();self.rebuild=True
        self.art={};self.game_start={};self.browser={};self.browser_at=0.;self.last_signature='';self.sequence=0
        self.loopback=Loopback();self.last_media={};self.last_game={};self.last_event='STARTED';self.event_id=0
        self.consumer=False
        self.telemetry=Telemetry();self.editor_started=0.;self.editor_key=''
        self.event_at_ms=int(time.time()*1000)
        self.usage_path=Path(os.environ['LOCALAPPDATA'])/'BMO/private/game-time.json';self.usage={'totals':{},'sessions':{}};self.usage_at=0.
        try:
            if self.usage_path.stat().st_size<16000:self.usage=json.loads(self.usage_path.read_text(encoding='utf-8'))
        except (OSError,ValueError):pass
    def emit(self,item):
        with self.output_lock:
            print(json.dumps(item,ensure_ascii=True,separators=(',',':')),flush=True)
    def art_packet(self,art):
        key=art['id']
        if key not in self.art:
            self.art[key]=True
            if len(self.art)>24:self.art.pop(next(iter(self.art)))
            self.emit({'type':'art','id':key,'data':base64.b64encode(art['bytes']).decode('ascii')})
        return {'cover':key,'palette':art['palette'],'background':art['background']}
    async def thumbnail(self,reference):
        if reference is None:return {}
        from winrt.windows.storage.streams import DataReader
        stream=await reference.open_read_async()
        try:
            size=int(stream.size)
            if size<1 or size>4_000_000:return {}
            reader=DataReader(stream)
            try:
                loaded=await reader.load_async(size);raw=bytearray(loaded);reader.read_bytes(raw)
                return self.art_packet(normalize(raw))
            finally:reader.detach_stream();reader.close()
        finally:stream.close()
    async def load_thumbnail(self,key,entry,reference):
        try:
            art=await asyncio.wait_for(self.thumbnail(reference),4)
            if self.props.get(key) is entry:entry.update(art);self.signal()
        except Exception as error:self.emit({'type':'warning','component':'thumbnail','error':str(error)[:240]})
    def signal(self,*_):self.loop.call_soon_threadsafe(self.changed.set)
    def sessions_changed(self,*_):self.rebuild=True;self.signal()
    def property_changed(self,key):
        def callback(*_):
            self.loop.call_soon_threadsafe(self.dirty.add,key);self.signal()
        return callback
    def attach(self):
        for obj,remove,token in self.handlers:
            try:getattr(obj,remove)(token)
            except Exception:pass
        self.handlers=[];self.sessions=list(self.manager.get_sessions());self.props={};self.dirty=set(range(len(self.sessions)))
        for key,session in enumerate(self.sessions):
            for event,callback in [('media_properties_changed',self.property_changed(key)),('playback_info_changed',self.signal),('timeline_properties_changed',self.signal)]:
                token=getattr(session,'add_'+event)(callback);self.handlers.append((session,'remove_'+event,token))
        self.rebuild=False
    def browser_input(self):
        for line in sys.stdin:
            try:
                if len(line)>16000:continue
                item=json.loads(line)
                if item.get('type')=='browser':
                    self.browser=item['media'];self.browser_at=time.monotonic();self.signal()
                elif item.get('type')=='consumer':self.consumer=bool(item.get('active'));self.signal()
            except Exception:pass
        os._exit(0) # El puente propietario cerró el pipe; no dejar capturadores huérfanos.
    async def media_sessions(self):
        from winrt.windows.media import MediaPlaybackType
        from winrt.windows.media.control import GlobalSystemMediaTransportControlsSessionPlaybackStatus as Status
        result=[]
        current=self.manager.get_current_session()
        current_id=current.source_app_user_model_id if current else ''
        for key,session in enumerate(self.sessions):
            try:
                if key in self.dirty:
                    props=await asyncio.wait_for(session.try_get_media_properties_async(),3)
                    source=session.source_app_user_model_id
                    kind='music' if props.playback_type==MediaPlaybackType.MUSIC else 'video' if props.playback_type==MediaPlaybackType.VIDEO else 'media'
                    platform='Spotify' if 'spotify' in source.lower() else 'Chrome' if 'chrome' in source.lower() else 'Edge' if 'edge' in source.lower() else source[:100]
                    if platform in ('Chrome','Edge'):kind='media' # Chrome anuncia incluso anuncios de video como MUSIC.
                    entry={'id':hashlib.sha256((source+':'+str(key)).encode()).hexdigest()[:16],'source':source[:200],
                           'platform':platform,'kind':kind,'title':props.title[:500],'artist':props.artist[:300],
                           'album':props.album_title[:300],'cover':'','palette':[],'background':[153,214,170]}
                    # Spotify es un servicio musical; YouTube genérico sigue el tipo que entregue Windows.
                    if platform=='Spotify':entry['kind']='music'
                    self.props[key]=entry;self.dirty.discard(key)
                    asyncio.create_task(self.load_thumbnail(key,entry,props.thumbnail))
                entry=dict(self.props.get(key,{}))
                if not entry:continue
                playback=session.get_playback_info();state=playback.playback_status
                entry['state']='playing' if state==Status.PLAYING else 'paused' if state==Status.PAUSED else 'stopped'
                timeline=session.get_timeline_properties();duration=(timeline.end_time-timeline.start_time).total_seconds()
                position=(timeline.position-timeline.start_time).total_seconds()
                if entry['state']=='playing':position+=max(0,min(86400,(datetime.now(timezone.utc)-timeline.last_updated_time).total_seconds()))
                entry['duration']=max(0,duration);entry['position']=max(0,min(duration,position)) if duration>0 else 0
                entry['current']=session.source_app_user_model_id==current_id
                result.append(entry)
            except Exception as error:
                self.emit({'type':'warning','component':'GSMTC','error':type(error).__name__})
        # La extensión únicamente complementa una sesión real de Chrome/Edge coincidente.
        browser=self.browser if time.monotonic()-self.browser_at<5 else {}
        if browser:
            for entry in result:
                if entry['platform'] not in ('Chrome','Edge'):continue
                a=' '.join(entry['title'].lower().split());b=' '.join(browser.get('title','').lower().split())
                if not a or not b or (a not in b and b not in a):continue
                entry.update({key:browser[key] for key in ('title','artist','platform','kind','state') if key in browser})
                entry['browser_enriched']=True
                url=browser.get('artwork','')
                if url and url!=self.props.get('browser_url'):
                    self.props['browser_url']=url
                    self.props['browser_art']={};asyncio.create_task(self.load_browser_art(url))
                if url:entry.update(self.props.get('browser_art',{}))
                break
        return result
    async def load_browser_art(self,url):
        try:
            art=await asyncio.to_thread(download,url,{'i.ytimg.com','i.scdn.co','mosaic.scdn.co','lh3.googleusercontent.com'})
            if self.props.get('browser_url')==url:self.props['browser_art']=self.art_packet(art);self.signal()
        except Exception:pass
    async def game(self):
        found=[]
        for proc in psutil.process_iter(['name','pid','create_time']):
            name=(proc.info['name'] or '').lower()
            if name not in GAMES:continue
            found.append(proc.info)
        if not found:return {}
        selected=next((p for p in found if p['name'].lower()==foreground_process()),found[0])
        name=selected['name'].lower();key=str(selected['pid'])+':'+str(selected['create_time'])
        entry={'id':key,'title':'Blasphemous' if name=='blasphemous.exe' else selected['name'][:-4],
               'process':selected['name'],'kind':'game','platform':'Windows','state':'running','cover':'',
               'elapsed':max(0,time.time()-selected['create_time']),'background':[153,214,170],'palette':[]}
        cache=self.game_start.get(key)
        if cache is None:
            cache={};self.game_start={key:cache}
            if name=='blasphemous.exe':
                asyncio.create_task(self.load_game_art(cache))
        entry.update(cache);return entry
    async def load_game_art(self,cache):
        try:
            art=await asyncio.to_thread(download,'https://cdn.akamai.steamstatic.com/steam/apps/774361/library_600x900.jpg',{'cdn.akamai.steamstatic.com'})
            cache.update(self.art_packet(art));self.signal()
        except Exception:pass
    def event(self,media,game):
        previous=self.last_media;old_game=self.last_game;event=None
        if old_game and game.get('id')!=old_game.get('id'):self.record_game_time(old_game,True)
        if game:self.record_game_time(game)
        if game.get('id')!=old_game.get('id'):event='GAME_STARTED' if game else 'GAME_STOPPED'
        elif media.get('state')=='playing' and not previous:event='MEDIA_STARTED'
        elif not media and previous:event='MEDIA_STOPPED'
        elif media.get('title')!=previous.get('title') or media.get('id')!=previous.get('id'):event='MEDIA_CHANGED'
        elif media.get('state')!=previous.get('state'):
            event='MEDIA_RESUMED' if media.get('state')=='playing' else 'MEDIA_PAUSED' if media.get('state')=='paused' else 'MEDIA_STOPPED'
        if event:self.last_event=event;self.event_id+=1;self.event_at_ms=int(time.time()*1000)
        self.last_media=dict(media);self.last_game=dict(game)
    def record_game_time(self,game,force=False):
        if not force and time.monotonic()-self.usage_at<30:return
        self.usage_at=time.monotonic();key=game['id'];seconds=max(0,game.get('elapsed',0));title=game['title']
        old=self.usage['sessions'].get(key,0);increment=max(0,seconds-old)
        self.usage['totals'][title]=round(self.usage['totals'].get(title,0)+increment,1);self.usage['sessions'][key]=seconds
        while len(self.usage['sessions'])>32:self.usage['sessions'].pop(next(iter(self.usage['sessions'])))
        try:
            self.usage_path.parent.mkdir(parents=True,exist_ok=True);temporary=self.usage_path.with_suffix('.tmp')
            temporary.write_text(json.dumps(self.usage),encoding='utf-8');temporary.replace(self.usage_path)
        except OSError:pass
    async def run(self):
        from winrt.windows.media.control import GlobalSystemMediaTransportControlsSessionManager as Manager
        self.loop=asyncio.get_running_loop();self.changed=asyncio.Event()
        threading.Thread(target=self.browser_input,daemon=True).start()
        while True:
            try:
                self.manager=await Manager.request_async()
                a=self.manager.add_sessions_changed(self.sessions_changed)
                b=self.manager.add_current_session_changed(self.signal)
                last_refresh=0;snapshot={};me=psutil.Process();me.cpu_percent();last_resources=0;resources={}
                try:
                    while True:
                        now=time.monotonic()
                        if now-last_resources>5:
                            last_resources=now;resources={'cpu_percent':me.cpu_percent(),'ram_mb':round(me.memory_info().rss/1048576,1),'gpu_used':False}
                        if self.rebuild:self.attach()
                        if self.changed.is_set() or now-last_refresh>=1:
                            self.changed.clear();last_refresh=now;sessions=await self.media_sessions();game=await self.game()
                            active=[m for m in sessions if m['state']=='playing']
                            paused=[m for m in sessions if m['state']=='paused']
                            media=next((m for m in active if m.get('current')),active[0] if active else paused[0] if paused else {})
                            self.event(media,game)
                            foreground=foreground_process()
                            programming=editor()
                            editor_key=(programming.get('editor',''),programming.get('project','')) if programming else ''
                            if editor_key!=self.editor_key:self.editor_started=now;self.editor_key=editor_key
                            if programming:programming['elapsed']=max(0,now-self.editor_started)
                            primary=game or (media if media.get('state') in ('playing','paused') else {})
                            if not primary and programming:primary={'kind':'programming','title':programming.get('project') or 'Programación','platform':programming['editor'],'cover':''}
                            snapshot={'primary':primary,'media':media,'game':game,'sessions':sessions,
                                      'programming':programming,
                                      'event':self.last_event,'event_id':self.event_id,'observer':'GSMTC',
                                      'event_at_ms':self.event_at_ms,
                                      'foreground':foreground if foreground in PROGRAMMING or foreground in GAMES else '',
                                      'audio_scope':'system_mix','observed_at_ms':int(time.time()*1000)}
                            snapshot['resources']=resources
                            snapshot['game_time_totals']=dict(self.usage['totals'])
                        music=snapshot.get('media',{}).get('kind')=='music' and snapshot.get('media',{}).get('state')=='playing'
                        if music and self.consumer:self.loopback.enabled.set()
                        else:self.loopback.enabled.clear()
                        if self.consumer:self.telemetry.enabled.set()
                        else:self.telemetry.enabled.clear()
                        audio=self.loopback.snapshot() if music else dict(available=False,scope='system_mix',rms=0,bass=0,mid=0,treble=0,beat=False,silence=True,bpm=None)
                        self.emit({'type':'state',**snapshot,'audio':audio,'telemetry':self.telemetry.snapshot() if self.consumer else {}})
                        await asyncio.sleep(.1 if music else .35)
                finally:
                    self.manager.remove_sessions_changed(a);self.manager.remove_current_session_changed(b)
            except Exception as error:
                self.loopback.enabled.clear();self.emit({'type':'error','component':'GSMTC','error':type(error).__name__});await asyncio.sleep(3)

if __name__=='__main__':asyncio.run(Observer().run())
