const fs = require('node:fs');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const html = fs.readFileSync('index.html', 'utf8');
const scripts = [...html.matchAll(/<script([^>]*)>([\s\S]*?)<\/script>/g)];
assert.equal(scripts.length, 3);
assert(!/__SOURCE_|__DAY_IMAGE__|__NIGHT_IMAGE__|__VIDEO_(?:FWD|REV)__|__NUNITO_|__FONT_LICENSE__/.test(html));
assert(!/scrollIntoView|<iframe|<a\s|<img[^>]*https:|https?:\/\/fonts\./.test(html.replace(/<!--[\s\S]*?-->/g,'')));
const resources = JSON.parse(scripts[0][2]);
const vectors = JSON.parse(scripts[1][2]);
assert.equal(Object.keys(resources).length, 14);
assert.equal(Object.keys(vectors).length, 4);
const images = [...html.matchAll(/data:image\/webp;base64,([^']+)/g)];
assert.equal(images.length, 2);
for(const image of images) {
 const bytes=Buffer.from(image[1],'base64');
 assert.equal(bytes.toString('ascii',0,4),'RIFF');
 assert.equal(bytes.toString('ascii',8,12),'WEBP');
}
const videos = [...html.matchAll(/data:video\/mp4;base64,([^"]+)/g)];
assert.equal(videos.length, 2);
for(const video of videos) assert.equal(Buffer.from(video[1].slice(0,32),'base64').toString('ascii',4,8),'ftyp');
assert.equal((html.match(/data:font\/woff2;base64,/g)||[]).length, 3);
assert(html.includes('SIL OPEN FONT LICENSE'));
let checks=0;
function element() {return {innerHTML:'',textContent:'',hidden:false,scrollTop:0,dataset:{},style:{setProperty(){}},classList:{toggle(){}},addEventListener(){},querySelector(){return element()},querySelectorAll(){return []},focus(){},setAttribute(){},append(){},remove(){},select(){}}}
const elements={phone:element(),viewport:element(),overlay:element(),toast:element(),'preview-message':element(),'source-resources':{textContent:scripts[0][2]},'source-vectors':{textContent:scripts[1][2]}};
const ranges={volume:[0,100],balance:[-100,100],noise:[0,100],gain:[1,4],voice:[1,2],presence:[0,6],frequency:[2000,4000],lowmid:[-6,0],lowfreq:[200,500],outputgain:[-12,6],left:[0,100],right:[0,100]};
elements.viewport.querySelector=selector=>{const key=selector.match(/input\[data-key="([^"]+)"\]/)?.[1];return key?{...element(),min:ranges[key][0],max:ranges[key][1]}:element()};
const storage=new Map(),timers=new Map();let timerId=0;
const context=vm.createContext({console,document:{getElementById:id=>elements[id],documentElement:{},activeElement:element(),addEventListener(){},querySelectorAll(){return []},createElement:element},navigator:{language:'en',clipboard:{writeText:async()=>{}}},localStorage:{getItem:key=>storage.get(key),setItem:(key,value)=>storage.set(key,value)},matchMedia:()=>({matches:false,addEventListener(){}}),history:{replaceState(){},pushState(){}},location:{pathname:'/index.html',search:''},window:{addEventListener(){}},setTimeout:fn=>{timers.set(++timerId,fn);return timerId},clearTimeout:id=>timers.delete(id)});
vm.runInContext(scripts[2][2],context);
const run=code=>vm.runInContext(code,context);
function check(code){assert(run(code),code);checks++}
function click(action,data={}){run(`handleAction(${JSON.stringify(action)},{dataset:${JSON.stringify(data)}})`)}
function validateMarkup(markup) {
 const without=markup.replace(/<!--[\s\S]*?-->/g,'').replace(/<script[^>]*>[\s\S]*?<\/script>/g,'').replace(/<style[^>]*>[\s\S]*?<\/style>/g,'');
 const stack=[],voidTags=new Set(['meta','input','hr','br','img','link']);
 for(const m of without.matchAll(/<(\/?)([a-z][a-z0-9-]*)\b[^>]*>/gi)) {
  const tag=m[2].toLowerCase();if(voidTags.has(tag)||m[0].endsWith('/>'))continue;
  if(m[1])assert.equal(stack.pop(),tag,`Unbalanced ${tag}`);else stack.push(tag);
 }
 assert.equal(stack.length,0,'Unclosed tags');
 const ids=[...without.matchAll(/data-od-id="([^"]+)"/g)].map(m=>m[1]);
 assert.equal(ids.length,new Set(ids).size,'Duplicate inspectable IDs');
}
check("route==='home' && session==='OFF'");
check("settings.volume===75 && settings.text===1.3 && settings.clarity===true");
assert(elements.viewport.innerHTML.includes('home-screen'));
assert(!/hero|inventory|analysis|documentation/.test(elements.viewport.innerHTML));
validateMarkup(elements.viewport.innerHTML);
click('hearing');check("dialogType==='permission'");
click('deny-mic');check("session==='ERROR' && statusError===text('microphone_permission_required')");
click('hearing');click('allow-mic');check("dialogType==='notification-permission'");
click('deny-notifications');check("session==='STARTING'");
for(const [id,fn] of timers){timers.delete(id);fn()}
check("session==='ACTIVE'");
check("homeScreen().includes('meter active')");
click('hearing');check("session==='OFF'");
click('hearing');check("session==='STARTING'");click('hearing');check("session==='OFF'");
for(const [id,fn] of timers){timers.delete(id);fn()}check("session==='OFF'");
click('step',{key:'volume',delta:5});check('settings.volume===80');
run("updateValue('volume',120)");check('settings.volume===100');
run("updateValue('balance',5)");check('settings.balance===0');
run("updateValue('gain',3.2)");check('settings.gain===3.2');
check("JSON.parse(localStorage.getItem('shrobon.app.preferences')).gain===3.2");
click('theme-toggle');check("settings.theme==='dark' && !skyHold");
click('expand');check('expanded');validateMarkup(elements.viewport.innerHTML);
click('settings');check("route==='settings'");validateMarkup(elements.viewport.innerHTML);
click('toggle',{key:'advanced'});check('settings.advanced');validateMarkup(elements.viewport.innerHTML);
click('expand-tuning');check('tuningOpen');assert(elements.viewport.innerHTML.includes('outputgain-slider'));validateMarkup(elements.viewport.innerHTML);
for(const type of ['mic','output','theme','text','language','guidance','reset','extended','extra']){run(`showDialog('${type}')`);validateMarkup(elements.overlay.innerHTML);run('closeDialog()')}
click('select',{key:'output',value:'bluetooth_audio'});check("dialogType==='bluetooth'");click('close');check('settings.bluetoothAcknowledged');
click('toggle',{key:'extra'});click('preview-level',{level:3});click('confirm-extra');check('settings.extra && maxVolume()===150');
click('toggle',{key:'extended'});click('confirm-extended');click('level',{level:7});check('maxVolume()===300');
click('reset');click('close');check('settings.extra');
click('reset');click('confirm-reset');check('!settings.extra && settings.volume===75');
for(const locale of Object.keys(resources)) {
 run(`settings.language=${JSON.stringify(locale)};render()`);
 validateMarkup(elements.viewport.innerHTML);
 for(const page of ['home','settings','privacy','licenses','diagnostic_console']) {run(`navigate('${page}',false)`);validateMarkup(elements.viewport.innerHTML)}
}
run("settings.language='en';navigate('settings',false)");
click('privacy');check("route==='privacy'");click('back');check("route==='settings'");click('back');check("route==='home'");
run("navigate('diagnostic_console');logs=['test'];logSnapshot=['test']");click('clear-logs');check('logs.length===0 && logSnapshot.length===0');
validateMarkup(html);
console.log(`PASS: ${checks} interaction assertions, 70 localized screen renders, dialog markup, unique IDs, source assets, and self-contained HTML.`);
