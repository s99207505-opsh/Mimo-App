import {verify} from 'node:crypto';

const project='mimo-240d6';
const endpoint='https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com';
let cache, pending;
async function certificates() {
  if(cache?.until>Date.now())return cache.keys;
  if(!pending)pending=(async()=>{
    const response=await fetch(endpoint,{signal:AbortSignal.timeout(8000),redirect:'error'});
    if(!response.ok)throw Error('offline');
    const seconds=Number(response.headers.get('cache-control')?.match(/max-age=(\d+)/i)?.[1]||60);
    const keys=await response.json();
    cache={keys,until:Date.now()+seconds*1000};
    return keys;
  })().finally(()=>{pending=null});
  return pending;
}

export async function verifyFirebase(token){
  if(!token || token.length>8192 || !/^[\w-]+\.[\w-]+\.[\w-]+$/.test(token))return false;
  const [head,payload,sig]=token.split('.');
  let h,p;
  try{
    [h,p]=[head,payload].map(x=>JSON.parse(Buffer.from(x,'base64url').toString('utf8')));
  }catch{return false}
  if(h?.alg!=='RS256'||typeof h.kid!=='string'||!h.kid||p?.aud!==project||
    p.iss!=='https://securetoken.google.com/'+project||typeof p.sub!=='string'||
    !p.sub||p.sub.length>128||p.firebase?.sign_in_provider!=='google.com')return false;
  const now=Math.floor(Date.now()/1000);
  if(![p.exp,p.iat,p.auth_time].every(Number.isSafeInteger)||
     p.exp<=now||p.iat>now||p.auth_time>now||p.auth_time<=0||p.iat<=0)return false;
  const keys=await certificates();
  return Object.hasOwn(keys,h.kid)&&verify('RSA-SHA256',Buffer.from(head+'.'+payload),keys[h.kid],Buffer.from(sig,'base64url'));
}
