const allowed = new Set(['youtube.com','www.youtube.com','music.youtube.com','open.spotify.com']);
const tabs = new Map();let port=null,nextAttempt=0,activeTab=-1;
chrome.tabs.onActivated.addListener(info=>{activeTab=info.tabId;});
chrome.tabs.onRemoved.addListener(id=>tabs.delete(id));
chrome.runtime.onMessage.addListener((message,sender)=> {
  if(message.type!=='BMO_MEDIA'||!sender.tab)return;
  let origin;try{origin=new URL(sender.tab.url);}catch{return;}
  if(origin.protocol!=='https:'||!allowed.has(origin.hostname))return;
  tabs.set(sender.tab.id,{...message.media,at:Date.now(),active:sender.tab.active});
  for(const [id,value] of tabs)if(Date.now()-value.at>5000)tabs.delete(id);
  const values=[...tabs.entries()];
  const playing=values.filter(([,v])=>v.state==='playing');
  const candidate=playing.find(([id])=>id===activeTab)||playing[0]||values.find(([id])=>id===activeTab)||values.at(-1);
  if(!candidate)return;
  if(!port&&Date.now()>=nextAttempt) {
    nextAttempt=Date.now()+10000;port=chrome.runtime.connectNative('local.bmo.media');
    port.onDisconnect.addListener(()=>{void chrome.runtime.lastError;port=null;});
    port.onMessage.addListener(()=>{});
  }
  if(port)try{port.postMessage(candidate[1]);}catch{port=null;}
});
