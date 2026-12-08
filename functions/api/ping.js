export async function onRequest(context) {
  return new Response(JSON.stringify({ ok: true, runtime: 'cf-pages-functions' }), {
    headers: { 'content-type': 'application/json' }
  });
}
