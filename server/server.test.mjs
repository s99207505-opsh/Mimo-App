import test from 'node:test';
import assert from 'node:assert/strict';
import production,{createApi,context,jobs,run} from './index.mjs';
const server=createApi(async token=>token==='signed');
const headersFor=device=>({authorization:'Bearer signed','x-mimo-device':device});

test('constrains roles, models, number of workers, size and history',()=>{
  const task={role:'codigo',model:'other',task:'a'.repeat(500)};
  const plan=jobs(JSON.stringify({tasks:[{role:'constructor',task:'x'},task,task,task]}));
  assert.equal(plan.length,2);
  assert.equal(plan[0].model,'lite');
  assert.equal(plan[0].task.length,280);
  assert.deepEqual(jobs('no JSON'),[]);
  assert.equal(context(Array(30).fill({text:'a'})).length,24);
  assert.equal(context([{text:'a'.repeat(18000)}])[0].parts[0].text.length,16000);
});
test('new installations can check balance immediately and cannot manage server credentials',async t=>{
  const original=global.fetch;
  t.after(()=>{global.fetch=original});
  const req=(path,token)=>new Request('https://test/'+path,{method:'POST',headers:token?headersFor(token):{},body:'{}'});
  assert.equal((await server.fetch(req('generate'))).status,401);
  process.env.DATABASE_URL='postgres://example.invalid/database';
  let calls=0;
  global.fetch=async(url,opts)=>{
    calls++;
    assert.ok(url.endsWith('/sql'));
    assert.equal(JSON.parse(opts.body).params[1],'status');
    return Response.json({rows:[{result:{remaining:20,images:1}}]});
  };
  const token='a'.repeat(64);
  const result=await server.fetch(req('status',token));
  assert.equal((await result.json()).remaining,20);
  for(const route of ['key','pair','clear'])assert.equal((await server.fetch(req(route,token))).status,404);
  assert.equal(calls,1);
});
test('two bounded file reviews reach the coordinator, private thoughts do not',async t=>{
  const original=global.fetch;
  t.after(()=>{global.fetch=original});
  const calls=[],events=[];
  const result=text=>({candidates:[{content:{parts:[{thought:true,text:'hidden'},{text}]}}]});
  global.fetch=async(url,opts)=>{
    if(url.includes('?pageSize'))return Response.json({models:['gemini-3.5-flash-lite','gemini-3.8-flash'].map(name=>({name:'models/'+name,supportedGenerationMethods:['generateContent']}))});
    const body=JSON.parse(opts.body);
    calls.push(body);
    if(calls.length===1)return Response.json(result(JSON.stringify({tasks:[{role:'analise',task:'review'},{role:'codigo',task:'solve',model:'flash'}]})));
    if(calls.length<=3)return Response.json(result('report'+calls.length));
    return new Response('data: '+JSON.stringify(result('final'))+'\n\n');
  };
  await run({kind:'thinking',prompt:'help',file:'content-123',name:'file.txt'},'fake',new AbortController().signal,e=>events.push(e));
  assert.equal(calls.length,4);
  for(const c of calls)assert.match(JSON.stringify(c),/content-123/);
  assert.match(JSON.stringify(calls.at(-1)),/report2.*report3/);
  assert.equal(events.at(-1).text,'final');
  assert(!JSON.stringify(events).includes('hidden'));
});
test('one image call without automatic paid retries',async t=>{
  const original=global.fetch;
  t.after(()=>{global.fetch=original});
  let count=0;
  global.fetch=async url=>{
    if(url.includes('?pageSize'))return Response.json({models:['gemini-3.5-flash-lite','gemini-3.1-flash-lite-image'].map(name=>({name,supportedGenerationMethods:['generateContent']}))});
    count++;
    return new Response('',{status:429});
  };
  await assert.rejects(run({kind:'image',prompt:'arte'},'fake2',new AbortController().signal,()=>{}),/quota/);
  assert.equal(count,1);
});

const catalog=(...names)=>Response.json({models:names.map(name=>({name,supportedGenerationMethods:['generateContent']}))});
const sse=text=>'data: '+JSON.stringify({candidates:[{content:{parts:[{text}]}}]})+'\n\n';
const exhausted='data: {"error":{"code":429,"status":"RESOURCE_EXHAUSTED"}}\n\n';
test('Flash retries with ranked free models using exactly the same context and attachments',async t=>{
  const calls=[], events=[], original=global.fetch;
  t.after(()=>{global.fetch=original});
  global.fetch=async(url,opts)=>{
    if(url.includes('?pageSize'))return catalog('gemini-3.1-flash-lite','gemini-3.5-flash-lite','gemini-3.8-flash','gemini-3.5-flash');
    calls.push([url,opts.body]);
    return calls.length===1?new Response(null,{status:429}):new Response(calls.length===2?exhausted:sse('resposta'));
  };
  await run({kind:'flash',history:[{role:'model',text:'anterior'}],prompt:'continue',instructions:'curto',
    file:'dados',photo:'/9j/abc',search:true},'switch',new AbortController().signal,e=>events.push(e));
  assert.deepEqual(calls.map(([u])=>u.split('/').pop().split(':')[0]),
    ['gemini-3.5-flash-lite','gemini-3.8-flash','gemini-3.1-flash-lite']);
  assert.equal(new Set(calls.map(c=>c[1])).size,1);
  for(const value of ['anterior','continue','curto','dados','/9j/abc','googleSearch'])assert.ok(calls[0][1].includes(value));
  assert.deepEqual(events.filter(e=>e.text),[{text:'resposta'}]);
});
test('never restart partial text or retry an unrelated failure',async t=>{
  const original=global.fetch;
  t.after(()=>{global.fetch=original});
  for(const partial of [true,false]){
    let count=0;
    global.fetch=async url=>{
      if(url.includes('?pageSize'))return catalog('gemini-3.8-flash','gemini-3.1-flash-lite');
      count++;
      return partial?new Response(sse('inicio')+exhausted):new Response(null,{status:403});
    };
    await assert.rejects(run({kind:'pro',prompt:'oi'},'partial',new AbortController().signal,()=>{}),partial?/generation/:/permission/);
    assert.equal(count,1);
  }
});
test('Thinking skips exhausted planner model in workers and preserves report in synthesis',async t=>{
  const original=global.fetch, calls=[];
  t.after(()=>{global.fetch=original});
  global.fetch=async(url,opts)=>{
    if(url.includes('?pageSize'))return catalog('gemini-3.8-flash','gemini-3.5-flash-lite');
    calls.push([url,opts.body]);
    if(calls.length===1)return new Response(null,{status:429});
    if(calls.length===4)return new Response(sse('fim'));
    const text=calls.length===2?'{"tasks":[{"role":"codigo","task":"ler"}]}':'parecer';
    return Response.json({candidates:[{content:{parts:[{text}]}}]});
  };
  await run({kind:'thinking',prompt:'teste'},'team',new AbortController().signal,()=>{});
  assert.equal(calls.length,4);
  assert.ok(calls.slice(1).every(([url])=>url.includes('3.8-flash')));
  assert.match(calls[3][1],/parecer/);
});
test('one credit reservation per turn, refunded when all models reject for quota',async t=>{
  const original=global.fetch, env={...process.env};
  t.after(()=>{global.fetch=original;process.env=env});
  process.env.DATABASE_URL='postgres://example.invalid/db';
  process.env.MIMO_SIGNING_KEY=(await import('node:crypto')).generateKeyPairSync('ed25519').privateKey.export({type:'pkcs8',format:'pem'});
  for(const all of [true,false]){
    const ops=[],attempts=[];
    global.fetch=async(url,opts)=>{
      const body=JSON.parse(opts.body);
      if(url.endsWith('/sql')){
        ops.push(body.params[1]);
        return Response.json({rows:[{result:{configured:false,remaining:20}}]});
      }
      if(body.op==='models')return catalog('gemini-3.8-flash','gemini-3.5-flash-lite','gemini-3.5-flash');
      attempts.push(body.model);
      return all||attempts.length===1?new Response(null,{status:429}):new Response(sse('ok'));
    };
    const req=new Request('https://test/generate',{method:'POST',headers:headersFor('a'.repeat(64)),
      body:JSON.stringify({kind:'pro',prompt:'teste'})});
    const out=await (await server.fetch(req)).text();
    assert.match(out,all?/"error":"quota"/:/"done":true/);
    assert.deepEqual(attempts,['gemini-3.8-flash','gemini-3.5-flash-lite']);
    assert.deepEqual(ops,['status','reserve',all?'refund':'finish']);
  }
});
test('temporary outage waits and retries once before text, preserving the payload',async t=>{
  const original=global.fetch, calls=[], events=[];
  t.after(()=>{global.fetch=original});
  global.fetch=async(url,opts)=>{
    if(url.includes('?pageSize'))return catalog('gemini-3.8-flash');
    calls.push(opts.body);
    return calls.length===1?new Response(null,{status:503}):new Response(sse('online'));
  };
  await run({kind:'pro',prompt:'oi'},'outage',new AbortController().signal,e=>events.push(e));
  assert.equal(calls.length,2);
  assert.equal(calls[0],calls[1]);
  assert.equal(events.at(-1).text,'online');
  calls.length=0;
  global.fetch=async()=>{calls.push('failed');return new Response(null,{status:502})};
  await assert.rejects(run({kind:'pro',prompt:'oi'},'outage',new AbortController().signal,()=>{}),/generation/);
  assert.equal(calls.length,2);
});

test('empty credit balance wins even if the model catalogue is unavailable',async t=>{
  const original=global.fetch,env={...process.env};
  t.after(()=>{global.fetch=original;process.env=env});
  process.env.DATABASE_URL='postgres://example.invalid/db';
  process.env.MIMO_SIGNING_KEY=(await import('node:crypto')).generateKeyPairSync('ed25519').privateKey.export({type:'pkcs8',format:'pem'});
  let remaining=0, lookups=0;
  global.fetch=async url=>{
    if(url.endsWith('/sql'))return Response.json({rows:[{result:{remaining,configured:false}}]});
    lookups++;
    return new Response(null,{status:429});
  };
  const ask=async path=>(await server.fetch(new Request('https://test/'+path,{method:'POST',headers:headersFor('f'.repeat(64)),body:JSON.stringify({kind:'flash',prompt:'oi'})}))).json();
  assert.equal((await ask('status')).remaining,0);
  assert.equal((await ask('generate')).error,'limit');
  assert.equal(lookups,0);
  remaining=1;
  assert.equal((await ask('status')).remaining,1);
  assert.equal(lookups,0);
});
test('Hyox routes only Gemini text even when OpenAI is advertised',async t=>{
  const original=global.fetch,env={...process.env};
  t.after(()=>{global.fetch=original;process.env=env});
  process.env.MIMO_SIGNING_KEY=(await import('node:crypto')).generateKeyPairSync('ed25519').privateKey.export({type:'pkcs8',format:'pem'});
  for(const preferOpenAI of [false,true]){
    const {run:chat}=await import('./index.mjs?prefer='+preferOpenAI);
    const calls=[],events=[];
    global.fetch=async(url,opts)=>{
      assert.equal(url,'https://x7x3pnusm4.apps.bot-hosting.cloud/mimo/v1');
      assert.ok(opts.headers['x-signature']);
      assert.equal(opts.headers.authorization,undefined);
      const body=JSON.parse(opts.body);
      calls.push(body.op);
      if(body.op==='models')return Response.json({openai:'gpt-5-mini',preferOpenAI,
        models:[{name:'gemini-3.8-flash',supportedGenerationMethods:['generateContent']}]});
      assert.equal(body.op,'stream');
      assert.equal(body.model,'gemini-3.8-flash');
      assert.equal(body.payload.contents[0].parts[0].text,'antes');
      assert.match(JSON.stringify(body.payload),/arquivo.txt/);
      return new Response(sse('ok-gemini'));
    };
    await chat({kind:'pro',prompt:'continue',history:[{role:'model',text:'antes'}],file:'conteúdo',name:'arquivo.txt'},
      null,new AbortController().signal,e=>events.push(e));
    assert.deepEqual(calls,['models','stream']);
    assert.equal(events.at(-1).text,'ok-gemini');
  }
});

test('image reservation forwards prompt and reference exclusively to Gemini',async t=>{
  const original=global.fetch, env={...process.env};
  t.after(()=>{global.fetch=original;process.env=env});
  process.env.DATABASE_URL='postgres://example.invalid/db';
  process.env.MIMO_SIGNING_KEY=(await import('node:crypto')).generateKeyPairSync('ed25519').privateKey.export({type:'pkcs8',format:'pem'});
  const app=(await import('./index.mjs?imagePlugin')).createApi(async token=>token==='signed');
  const actions=[],ops=[];
  global.fetch=async(url,opts)=>{
    const body=JSON.parse(opts.body);
    if(url.endsWith('/sql')){
      actions.push(body.params[1]);
      if(body.params[1]==='reserve')assert.equal(body.params[3],'image');
      return Response.json({rows:[{result:{configured:false,remaining:10}}]});
    }
    assert.ok(opts.headers['x-signature']);
    ops.push(body.op);
    if(body.op==='models')return Response.json({openai:'gpt-5-mini',models:[
      {name:'gemini-3.8-flash',supportedGenerationMethods:['generateContent']},
      {name:'gemini-3.1-flash-image',supportedGenerationMethods:['generateContent']}]});
    assert.equal(body.model,'gemini-3.1-flash-image');
    assert.equal(body.payload.contents[0].parts[0].text,'céu');
    assert.equal(body.payload.contents[0].parts[1].inlineData.data,'/9j/abc');
    return Response.json({candidates:[{content:{parts:[{inlineData:{mimeType:'image/png',data:'ZmFrZQ=='}}]}}]});
  };
  const req=new Request('https://test/generate',{method:'POST',headers:headersFor('a'.repeat(64)),
    body:JSON.stringify({kind:'image',photo:'/9j/abc',prompt:'céu'})});
  const out=await (await app.fetch(req)).text();
  assert.match(out,/"image":"ZmFrZQ=="/);
  assert.doesNotMatch(out,/céu estrelado/);
  assert.deepEqual(ops,['models','generate']);
  assert.deepEqual(actions,['status','reserve','finish']);
});
test('plugin dispatch refuses unknown tools, extra parameters, cancellations and text requests',async()=>{
  const {dispatchPlugin}=await import('./plugins.mjs');
  let renders=0;
  const ok={plugin:'generate_image',prompt:'arte'};
  const cap={render:()=>renders++,signal:new AbortController().signal};
  for(const bad of [{...ok,plugin:'constructor'},{...ok,url:'https://example.invalid'}, {...ok,prompt:''}]){
    await assert.rejects(dispatchPlugin('image',bad,cap),/generation/);
  }
  await assert.rejects(dispatchPlugin('flash',ok,cap),/generation/);
  await assert.rejects(dispatchPlugin('image',ok,{...cap,signal:AbortSignal.abort()}));
  assert.equal(renders,0);
});

import {generateKeyPairSync,sign as signToken} from 'node:crypto';
import {verifyFirebase} from './auth.mjs';
test('only a valid Google login issued by the Mimo project can reach the budget',async t=>{
  const device='b'.repeat(64);
  const original=global.fetch;
  t.after(()=>{global.fetch=original});
  const {publicKey,privateKey}=generateKeyPairSync('rsa',{modulusLength:2048});
  const now=Math.floor(Date.now()/1000);
  const encode=x=>Buffer.from(JSON.stringify(x)).toString('base64url');
  const jwt=(claims={},kid='test')=>{
    const message=encode({alg:'RS256',kid})+'.'+encode({aud:'mimo-240d6',iss:'https://securetoken.google.com/mimo-240d6',
      sub:'test',firebase:{sign_in_provider:'google.com'},iat:now-10,auth_time:now-20,exp:now+3600,...claims});
    return message+'.'+signToken('RSA-SHA256',Buffer.from(message),privateKey).toString('base64url');
  };
  let dbCalls=0;
  global.fetch=async url=>{
    if(url.endsWith('/sql')){
      dbCalls++;
      return Response.json({rows:[{result:{remaining:20}}]});
    }
    assert.equal(url,'https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com');
    return Response.json({test:publicKey.export({type:'spki',format:'pem'})});
  };
  const status=(token,deviceId=device)=>production.fetch(new Request('https://test/status',{
    method:'POST',headers:{authorization:'Bearer '+token,'x-mimo-device':deviceId}
  }));
  for(const token of [device,jwt({aud:'other'}),jwt({iss:'other'}),jwt({exp:now-10}),jwt({firebase:{sign_in_provider:'anonymous'}}),
    jwt({},'unknown'),jwt().split('.').slice(0,2).join('.')+'.AAAA']){
    assert.equal((await status(token)).status,401);
  }
  assert.equal((await status(jwt(),'')).status,401);
  assert.equal(dbCalls,0);
  assert.ok(await verifyFirebase(jwt()));
  assert.equal((await status(jwt())).status,200);
  assert.equal(dbCalls,1);
});

import {
  MODEL_ROUTING,
  runNvidiaNimChat,
  runE2bCode,
  runDaytonaCommand,
  runBrowserbaseSearch,
  runBrowserlessScrape
} from './plugins.mjs';

test('cloud suite adapters route Flash/Pro/Thinking and call NVIDIA NIM, E2B, Daytona, Browserbase, Browserless safely', async t => {
  const original = global.fetch;
  t.after(() => { global.fetch = original; });
  assert.ok(MODEL_ROUTING.flash.nvidiaNim.length >= 2);
  assert.ok(MODEL_ROUTING.pro.nvidiaNim.length >= 2);
  assert.ok(MODEL_ROUTING.thinking.nvidiaNim[0].includes('deepseek-r1'));

  const seen = [];
  global.fetch = async (url, opts) => {
    seen.push({url, headers: opts.headers, body: opts.body});
    if (url.includes('integrate.api.nvidia.com')) {
      return Response.json({choices: [{message: {content: 'nim-ok'}}]});
    }
    if (url === 'https://api.e2b.app/sandboxes') {
      return Response.json({sandboxID: 'sbx1', envdAccessToken: 'tok', domain: 'e2b.app'});
    }
    if (url.includes('49999-sbx1.e2b.app/execute')) {
      return new Response('{"type":"stdout","text":"42"}');
    }
    if (url === 'https://app.daytona.io/api/sandbox') {
      return Response.json({id: 'dtn1', state: 'started'});
    }
    if (url.includes('proxy.app.daytona.io/toolbox/dtn1/process/execute')) {
      return Response.json({exitCode: 0, result: 'daytona-ok'});
    }
    if (url === 'https://api.browserbase.com/v1/search') {
      return Response.json({results: [{title: 'Mimo', url: 'https://example.com'}]});
    }
    if (url.startsWith('https://production-sfo.browserless.io/smart-scrape')) {
      return Response.json({ok: true, strategy: 'browser', markdown: '# Hello'});
    }
    throw new Error('Unexpected URL: ' + url);
  };

  const env = {
    NVIDIA_NIM_API_KEY: 'nvapi-test',
    E2B_API_KEY: 'e2b-test',
    DAYTONA_API_KEY: 'dtn-test',
    BROWSERBASE_API_KEY: 'bb-test',
    BROWSERLESS_API_KEY: 'bl-test'
  };

  const nim = await runNvidiaNimChat({tier: 'thinking', messages: [{role: 'user', content: '2+2'}]}, env);
  assert.equal(nim.choices[0].message.content, 'nim-ok');

  const e2b = await runE2bCode({code: 'print(42)'}, env);
  assert.equal(e2b.sandboxID, 'sbx1');
  assert.match(e2b.output, /42/);

  const dtn = await runDaytonaCommand({command: 'echo ok'}, env);
  assert.equal(dtn.result, 'daytona-ok');

  const bb = await runBrowserbaseSearch({query: 'mimo'}, env);
  assert.equal(bb.results[0].title, 'Mimo');

  const bl = await runBrowserlessScrape({url: 'https://example.com'}, env);
  assert.equal(bl.ok, true);
  assert.equal(seen.length, 7);
});
