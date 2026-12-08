// Is this link a media file, an HLS playlist, or just a web page? Runs as /api/check?url=...
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36';

const out = (o) => new Response(JSON.stringify(o), {
  headers: {
    'content-type': 'application/json; charset=utf-8',
    'access-control-allow-origin': '*',
    'cache-control': 'no-store'
  }
});

export async function onRequestGet({ request }) {
  const u = new URL(request.url).searchParams.get('url') || '';
  if (!/^https?:\/\//i.test(u)) return out({ ok: false, kind: 'bad', label: 'لينك غير صالح', hint: 'اللينك لازم يبدأ بـhttp' });
  let status = 0, ct = '', body = '';
  try {
    const r = await fetch(u, {
      headers: { 'user-agent': UA, accept: '*/*', range: 'bytes=0-2047' },
      redirect: 'follow'
    });
    status = r.status;
    ct = (r.headers.get('content-type') || '').toLowerCase();
    if (!/^(video|audio)\//.test(ct)) body = (await r.text()).slice(0, 4096);
  } catch (e) {
    return out({ ok: false, kind: 'dead', label: 'اللينك مش رادّ', hint: 'مفيش رد من السيرفر: ' + e.message });
  }
  const head = body.trim().slice(0, 64);
  if (status === 403 || status === 503 || /just a moment|challenge-platform|cf-mitigated/i.test(body)) {
    return out({ ok: false, kind: 'blocked', label: 'السيرفر رافض الوصول (حماية Cloudflare)', hint: 'الصفحة بتحمي نفسها من الفتح المباشر، فمش مضمون تشتغل جوه التطبيق' });
  }
  if (/mpegurl|vnd\.apple/i.test(ct) || head.startsWith('#EXTM3U')) return out({ ok: true, kind: 'hls', label: 'بث HLS (m3u8)' });
  if (/dash\+xml/i.test(ct)) return out({ ok: true, kind: 'dash', label: 'بث DASH (mpd)' });
  if (/^(video|audio)\//.test(ct)) return out({ ok: true, kind: 'video', label: 'ملف فيديو مباشر (' + ct.split(';')[0] + ')' });
  if (/text\/html|xhtml/i.test(ct)) {
    const m3u8 = body.match(/https?:\/\/[^"'\s]+\.m3u8[^"'\s]*/i);
    const mp4 = body.match(/https?:\/\/[^"'\s]+\.mp4[^"'\s]*/i);
    return out({
      ok: false, kind: 'page', label: 'صفحة ويب مش ملف فيديو',
      hint: 'دي صفحة HTML' + (m3u8 ? '، وجواها لينك بث m3u8: ' + m3u8[0] : mp4 ? '، وجواها لينك mp4: ' + mp4[0] : '، ومفيش جواها لينك فيديو ظاهر'),
      found: m3u8 ? m3u8[0] : (mp4 || '')
    });
  }
  if (/octet-stream/i.test(ct)) return out({ ok: true, kind: 'binary', label: 'ملف ثنائي (' + ct.split(';')[0] + ')' });
  return out({ ok: false, kind: 'unknown', label: 'نوع مش معروف (' + (ct || 'مفيش content-type') + ')', hint: 'مش باين إنه فيديو' });
}
