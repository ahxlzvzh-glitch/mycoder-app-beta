/**
 * MyCoder gateway — Cloudflare Worker (module syntax).
 *
 * Why this exists: the old HTML build shipped provider keys and a shared password inside
 * the client. Here the APK only knows this Worker's URL plus a user token, and every
 * upstream key lives in Cloudflare secrets.
 *
 * Secrets / vars (see wrangler.toml and README-FA.md):
 *   MYCODER_TOKEN   (secret) bearer token the app must send. No default, no hardcoded value.
 *   UPSTREAM_KEY    (secret) provider API key.
 *   UPSTREAM_BASE   (var)    e.g. https://api.openai.com/v1 (OpenAI-compatible endpoint).
 *   DEFAULT_MODEL   (var)    model id used when the client does not map one.
 *   MODEL_MAP       (var)    optional JSON: {"claude-sonnet-4.5":"gpt-4o-mini"}
 *   IMAGE_MODEL     (var)    optional model for POST /v1/image.
 *
 * Contract the Android client expects (server sent events):
 *   data: {"delta":"text"}
 *   data: {"tool_calls":[{"id":"..","name":"..","arguments":{..}}]}
 *   data: {"error":".."}
 *   data: [DONE]
 */

const JSON_HEADERS = { 'content-type': 'application/json; charset=utf-8' };

function cors(extra = {}) {
  return {
    'access-control-allow-origin': '*',
    'access-control-allow-headers': 'authorization, content-type',
    'access-control-allow-methods': 'GET, POST, OPTIONS',
    ...extra,
  };
}

function json(body, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: cors(JSON_HEADERS) });
}

function unauthorized(message) {
  return json({ error: message }, 401);
}

function sseStream(handler) {
  const encoder = new TextEncoder();
  return new Response(
    new ReadableStream({
      async start(controller) {
        const send = (payload) =>
          controller.enqueue(encoder.encode(`data: ${JSON.stringify(payload)}\n\n`));
        try {
          await handler(send);
          controller.enqueue(encoder.encode('data: [DONE]\n\n'));
        } catch (error) {
          send({ error: String((error && error.message) || error) });
          controller.enqueue(encoder.encode('data: [DONE]\n\n'));
        } finally {
          controller.close();
        }
      },
    }),
    {
      headers: cors({
        'content-type': 'text/event-stream; charset=utf-8',
        'cache-control': 'no-cache',
        connection: 'keep-alive',
      }),
    },
  );
}

function mappedModel(env, model) {
  let map = {};
  if (env.MODEL_MAP) {
    try {
      map = JSON.parse(env.MODEL_MAP);
    } catch {
      map = {};
    }
  }
  return map[model] || model || env.DEFAULT_MODEL;
}

/** OpenAI-compatible request body built from the app's payload. */
function upstreamChatBody(env, body) {
  const messages = [];
  if (body.system) messages.push({ role: 'system', content: body.system });
  for (const m of body.messages || []) {
    if (typeof m.content === 'string') {
      messages.push({ role: m.role || 'user', content: m.content });
    } else if (Array.isArray(m.content)) {
      const parts = m.content.map((p) => {
        if (p.type === 'image_url' && p.image_url && p.image_url.url) {
          return { type: 'image_url', image_url: { url: p.image_url.url } };
        }
        return { type: 'text', text: p.text || '' };
      });
      messages.push({ role: m.role || 'user', content: parts });
    } else if (m.role === 'tool') {
      messages.push({ role: 'tool', content: String(m.content || ''), tool_call_id: m.tool_call_id });
    }
  }
  const out = {
    model: mappedModel(env, body.model),
    messages,
    stream: true,
  };
  if (Array.isArray(body.tools) && body.tools.length) {
    out.tools = body.tools;
    out.tool_choice = body.tool_choice || 'auto';
  }
  if (typeof body.temperature === 'number') out.temperature = body.temperature;
  return out;
}

/** Reads an upstream OpenAI-style SSE stream and re-emits it in MyCoder's shape. */
async function* forwardChat(env, body, signal) {
  const base = String(env.UPSTREAM_BASE || '').replace(/\/+$/g, '');
  if (!base) throw new Error('UPSTREAM_BASE تنظیم نشده است (vars در wrangler.toml).');
  if (!env.UPSTREAM_KEY) throw new Error('UPSTREAM_KEY تنظیم نشده است (secret در Cloudflare).');

  const upstream = await fetch(`${base}/chat/completions`, {
    method: 'POST',
    headers: {
      authorization: `Bearer ${env.UPSTREAM_KEY}`,
      'content-type': 'application/json',
      accept: 'text/event-stream',
    },
    body: JSON.stringify(upstreamChatBody(env, body)),
    signal,
  });

  if (!upstream.ok || !upstream.body) {
    const text = await upstream.text().catch(() => '');
    throw new Error(`upstream ${upstream.status}: ${text.slice(0, 300)}`);
  }

  const reader = upstream.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  const calls = [];
  let sawDone = false;

  const takeLine = (line) => {
    const trimmed = line.trim();
    if (!trimmed.startsWith('data:')) return null;
    const payload = trimmed.slice(5).trim();
    if (payload === '[DONE]') {
      sawDone = true;
      return null;
    }
    let parsed;
    try {
      parsed = JSON.parse(payload);
    } catch {
      return null;
    }
    if (parsed.error) {
      return { error: String(parsed.error.message || parsed.error) };
    }
    const delta = parsed.choices && parsed.choices[0] && parsed.choices[0].delta;
    if (!delta) return null;
    if (Array.isArray(delta.tool_calls)) {
      for (const fragment of delta.tool_calls) {
        const index = fragment.index ?? calls.length;
        while (calls.length <= index) calls.push({ id: null, name: '', arguments: '' });
        const slot = calls[index];
        if (fragment.id) slot.id = fragment.id;
        if (fragment.function && fragment.function.name) slot.name += fragment.function.name;
        if (fragment.function && fragment.function.arguments) slot.arguments += fragment.function.arguments;
      }
      return null;
    }
    if (typeof delta.content === 'string' && delta.content.length) {
      return { delta: delta.content };
    }
    return null;
  };

  while (!sawDone) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    const lines = buffer.split('\n');
    buffer = lines.pop() ?? '';
    for (const line of lines) {
      const event = takeLine(line);
      if (event) yield event;
    }
  }
  if (buffer) {
    const event = takeLine(buffer);
    if (event) yield event;
  }
  if (calls.length) {
    yield {
      tool_calls: calls
        .filter((c) => c.name)
        .map((c) => {
          let args = {};
          try {
            args = c.arguments ? JSON.parse(c.arguments) : {};
          } catch {
            args = { _raw: c.arguments };
          }
          return { id: c.id || `call_${c.name}`, name: c.name, arguments: args };
        }),
    };
  }
}

async function handleImage(env, body) {
  const base = String(env.UPSTREAM_BASE || '').replace(/\/+$/g, '');
  if (!base) throw new Error('UPSTREAM_BASE تنظیم نشده است.');
  if (!env.UPSTREAM_KEY) throw new Error('UPSTREAM_KEY تنظیم نشده است.');
  const res = await fetch(`${base}/images/generations`, {
    method: 'POST',
    headers: { authorization: `Bearer ${env.UPSTREAM_KEY}`, 'content-type': 'application/json' },
    body: JSON.stringify({
      model: env.IMAGE_MODEL || 'gpt-image-1',
      prompt: String(body.prompt || ''),
      n: 1,
      size: env.IMAGE_SIZE || '1024x1024',
    }),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(`upstream ${res.status}`);
  const first = (data.data || [])[0] || {};
  if (first.b64_json) return { image: `data:image/png;base64,${first.b64_json}` };
  if (first.url) return { image: first.url };
  throw new Error('پاسخ تصویری ناشناخته بود.');
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === 'OPTIONS') return new Response(null, { status: 204, headers: cors() });

    if (url.pathname === '/v1/health') {
      return json({
        ok: true,
        gateway: 'mycoder',
        tokenConfigured: Boolean(env.MYCODER_TOKEN),
        upstreamConfigured: Boolean(env.UPSTREAM_BASE && env.UPSTREAM_KEY),
        upstreamBase: env.UPSTREAM_BASE || null,
        defaultModel: env.DEFAULT_MODEL || null,
      });
    }

    const path = url.pathname.replace(/^\/v1\//, '/');
    if (path !== 'chat' && path !== 'image' && path !== '/chat' && path !== '/image') {
      return json({ error: 'مسیر ناشناخته' }, 404);
    }

    // Auth: a token must be configured on the Worker and presented by the client.
    if (!env.MYCODER_TOKEN) {
      return json(
        { error: 'MYCODER_TOKEN روی Worker تنظیم نشده است. wrangler secret put MYCODER_TOKEN را اجرا کن.' },
        500,
      );
    }
    const header = request.headers.get('authorization') || '';
    const presented = header.startsWith('Bearer ') ? header.slice(7).trim() : '';
    if (presented !== env.MYCODER_TOKEN) return unauthorized('توکن نامعتبر است.');

    if (url.pathname.endsWith('/chat')) {
      if (request.method !== 'POST') return json({ error: 'فقط POST' }, 405);
      let body = {};
      try {
        body = await request.json();
      } catch {
        return json({ error: 'بدنهٔ JSON نامعتبر' }, 400);
      }
      return sseStream(async (send) => {
        for await (const event of forwardChat(env, body, request.signal)) send(event);
      });
    }

    if (request.method !== 'POST') return json({ error: 'فقط POST' }, 405);
    let imageBody = {};
    try {
      imageBody = await request.json();
    } catch {
      return json({ error: 'بدنهٔ JSON نامعتبر' }, 400);
    }
    try {
      return json(await handleImage(env, imageBody));
    } catch (error) {
      return json({ error: String((error && error.message) || error) }, 502);
    }
  },
};
