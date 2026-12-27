// Only server code selects the capability and supplies the scoped executor.
// Model output cannot set the provider, price, credentials, URL or attachment.
const registry = Object.freeze({
  generate_image: {
    kind: 'image',
    description: 'Gerar ou editar uma imagem usando o Gemini.',
    async execute({prompt}, {render, emit, signal}) {
      signal.throwIfAborted();
      const result = await render(prompt);
      const image = result.candidates?.[0]?.content?.parts?.find(p =>
        !p.thought && p.inlineData?.mimeType?.startsWith('image/') && p.inlineData.data
      )?.inlineData.data;
      if (typeof image !== 'string' || !image) throw new Error('empty');
      emit({image});
    }
  }
});

export function pluginFor(kind) {
  return Object.keys(registry).find(name => registry[name].kind === kind);
}

export async function dispatchPlugin(kind, args, capabilities) {
  const name = pluginFor(kind);
  if (!name || args?.plugin !== name || typeof args.prompt !== 'string' ||
      !args.prompt.trim() || args.prompt.length > 8000 ||
      Object.keys(args).some(k => k !== 'prompt' && k !== 'plugin')) {
    throw new Error('generation');
  }
  await registry[name].execute({prompt: args.prompt.trim()}, capabilities);
}

export {
  MODEL_ROUTING,
  runNvidiaNimChat,
  runE2bCode,
  runDaytonaCommand,
  runBrowserbaseSearch,
  runBrowserlessScrape
} from './cloud-suite.mjs';
