import assert from 'node:assert/strict';
import {connect,cycle} from '../orb/voice.js';
let time = 0;
const c = cycle(()=>{},()=>time);
for(let i=1;i<=1000;i++) {
  c.tick(time=i*30000-1);
  assert.equal(c.active,(i-1)%4);
  c.tick(++time);
  assert.equal(c.active,i%4);
}
c.move(-1);
assert.equal(c.active,3);
c.tick(time+=29999);
assert.equal(c.active,3);
c.tick(++time);
assert.equal(c.active,0);
const canvas=new EventTarget();
canvas.clientWidth=400;
const orb={}, label={}, uniforms={sceneMix:{value:[1,0,0,0]},speech:{value:{x:0,y:0}}};
const advance=connect(canvas,label,uniforms,false,orb);
const event=(type,x,y,pointerId=1)=>canvas.dispatchEvent(Object.assign(new Event(type),{clientX:x,clientY:y,pointerId}));
for(let i=0;i<10000;i++) {
  event('pointerdown',300,90);
  event('pointermove',170,93);
  event('pointerup',50,95);
  assert.equal(orb.mode(),(i+1)%4);
}
event('pointerdown',300,100);
event('pointercancel',40,105);
event('pointerdown',300,100);
event('pointerdown',15,100,2);
event('pointerup',50,100,2);
event('pointerup',10,100);
event('pointerdown',10,5);
event('pointerup',140,220);
assert.equal(orb.mode(),0);
orb.voice(2,-1);
advance(performance.now()+120);
assert.ok(uniforms.speech.value.x>.6 && uniforms.speech.value.x<=1);
assert.equal(uniforms.speech.value.y,0);
for(let i=1;i<=20;i++) advance(performance.now()+i*240);
assert.ok(uniforms.speech.value.x<.001);
console.log('1000 timed scene changes, 10000 synthetic swipes, pinch, vertical drag, cancel and voice decay passed.');
