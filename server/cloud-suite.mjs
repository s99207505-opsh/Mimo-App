// Server-side cloud adapters for NVIDIA NIM, E2B, Daytona, Browserbase, and Browserless.
// Keys are supplied strictly via environment variables (never accepted from untrusted model output).

export const MODEL_ROUTING = Object.freeze({
  flash: {
    gemini: ['gemini-2.5-flash', 'gemini-3.8-flash', 'gemini-2.5-flash-lite'],
    nvidiaNim: ['meta/llama-3.3-70b-instruct', 'nvidia/llama-3.1-nemotron-nano-8b-v1', 'mistralai/mistral-small-24b-instruct']
  },
  pro: {
    gemini: ['gemini-2.5-pro', 'gemini-2.5-flash', 'gemini-3.8-flash'],
    nvidiaNim: ['deepseek-ai/deepseek-v3.2', 'meta/llama-4-maverick-17b-128e-instruct', 'qwen/qwen3-235b-a22b']
  },
  thinking: {
    gemini: ['gemini-2.5-pro', 'gemini-3.8-flash', 'gemini-2.5-flash'],
    nvidiaNim: ['deepseek-ai/deepseek-r1', 'nvidia/llama-3.3-nemotron-super-49b-v1.5', 'qwen/qwq-32b']
  }
});

export async function runNvidiaNimChat({tier = 'pro', messages, model, maxTokens = 2048}, env = process.env, signal) {
  const key = (env.NVIDIA_NIM_API_KEY || '').trim();
  if (!key) throw new Error('nvidia_nim_key_missing');
  const chosenModel = model || (MODEL_ROUTING[tier] || MODEL_ROUTING.pro).nvidiaNim[0];
  const res = await fetch('https://integrate.api.nvidia.com/v1/chat/completions', {
    method: 'POST',
    signal,
    headers: {
      Authorization: `Bearer ${key}`,
      'Content-Type': 'application/json'
    },
    body: JSON.stringify({model: chosenModel, messages, max_tokens: maxTokens, stream: false})
  });
  if (!res.ok) throw new Error(`nvidia_nim_http_${res.status}`);
  return res.json();
}

export async function runE2bCode({code, language = 'python', templateID = 'code-interpreter-v1'}, env = process.env, signal) {
  const key = (env.E2B_API_KEY || '').trim();
  if (!key) throw new Error('e2b_key_missing');
  const createRes = await fetch('https://api.e2b.app/sandboxes', {
    method: 'POST',
    signal,
    headers: {'X-API-Key': key, 'Content-Type': 'application/json'},
    body: JSON.stringify({templateID, timeout: 180, allow_internet_access: true})
  });
  if (!createRes.ok) throw new Error(`e2b_create_http_${createRes.status}`);
  const sbx = await createRes.json();
  const domain = sbx.domain || 'e2b.app';
  const headers = {'Content-Type': 'application/json'};
  if (sbx.envdAccessToken) headers['X-Access-Token'] = sbx.envdAccessToken;
  const execRes = await fetch(`https://49999-${sbx.sandboxID}.${domain}/execute`, {
    method: 'POST',
    signal,
    headers,
    body: JSON.stringify({code, language})
  });
  if (!execRes.ok) throw new Error(`e2b_exec_http_${execRes.status}`);
  return {sandboxID: sbx.sandboxID, output: await execRes.text()};
}

export async function runDaytonaCommand({command, language = 'python', mode = 'shell'}, env = process.env, signal) {
  const key = (env.DAYTONA_API_KEY || '').trim();
  if (!key) throw new Error('daytona_key_missing');
  const createRes = await fetch('https://app.daytona.io/api/sandbox', {
    method: 'POST',
    signal,
    headers: {Authorization: `Bearer ${key}`, 'Content-Type': 'application/json'},
    body: JSON.stringify({language, autoStopInterval: 10})
  });
  if (!createRes.ok) throw new Error(`daytona_create_http_${createRes.status}`);
  const sbx = await createRes.json();
  const endpoint = mode === 'code' ? 'code-run' : 'execute';
  const payload = mode === 'code' ? {code: command, language} : {command};
  const execRes = await fetch(`https://proxy.app.daytona.io/toolbox/${sbx.id}/process/${endpoint}`, {
    method: 'POST',
    signal,
    headers: {Authorization: `Bearer ${key}`, 'Content-Type': 'application/json'},
    body: JSON.stringify(payload)
  });
  if (!execRes.ok) throw new Error(`daytona_exec_http_${execRes.status}`);
  return {sandboxId: sbx.id, ...(await execRes.json())};
}

export async function runBrowserbaseSearch({query, numResults = 5}, env = process.env, signal) {
  const key = (env.BROWSERBASE_API_KEY || '').trim();
  if (!key) throw new Error('browserbase_key_missing');
  const res = await fetch('https://api.browserbase.com/v1/search', {
    method: 'POST',
    signal,
    headers: {'X-BB-API-Key': key, 'Content-Type': 'application/json'},
    body: JSON.stringify({query, numResults, excerpts: true})
  });
  if (!res.ok) throw new Error(`browserbase_search_http_${res.status}`);
  return res.json();
}

export async function runBrowserlessScrape({url, formats = ['markdown', 'links']}, env = process.env, signal) {
  const token = (env.BROWSERLESS_API_KEY || '').trim();
  if (!token) throw new Error('browserless_key_missing');
  const res = await fetch(`https://production-sfo.browserless.io/smart-scrape?token=${encodeURIComponent(token)}`, {
    method: 'POST',
    signal,
    headers: {'Content-Type': 'application/json'},
    body: JSON.stringify({url, formats, onlyMainContent: true, blockAds: true})
  });
  if (!res.ok) throw new Error(`browserless_scrape_http_${res.status}`);
  return res.json();
}
