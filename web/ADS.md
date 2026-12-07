# Ad slots (King Kora web app)

Every slot is reserved in the layout and stays **empty and invisible** until a network is configured for it in `ads.config.json`. Slots that are configured keep a fixed height, so the page never shifts when an ad loads.

| Slot id | Where it sits | Reserved height |
|---|---|---|
| `ad-top` | directly under the header / download bar, above the page content | 90 px |
| `ad-feed-1` | inside the news feed, after the 3rd news card | 250 px |
| `ad-feed-2` | inside the news feed, after the 8th news card | 250 px |
| `ad-bottom` | end of the page, just above the floating bottom bar | 90 px |

## Wiring a network in

Open `ads.config.json`. Each slot takes:

- `network` - a label for whoever reads the file (`adsense`, `adsterra`, `monetag`, ...)
- `zoneId` - the network's zone / placement / ad-unit id
- `html` - a ready banner snippet (HTML string) to drop in as-is
- `script` - the network's tag (a `<script>` string) when it needs to run
- `height` - reserved height in px for that slot

A slot turns on when it has either `html`, or `zoneId` **and** `script`. Everything else stays off. To switch a network off again, empty its fields.

### AdSense

Paste the unit's markup into `html`:

```json
"ad-top": {
  "network": "adsense",
  "zoneId": "1234567890",
  "html": "<ins class=\"adsbygoogle\" style=\"display:block\" data-ad-client=\"ca-pub-XXXXXXXXXXXXXXXX\" data-ad-slot=\"1234567890\" data-ad-format=\"auto\" data-full-width-responsive=\"true\"></ins><script>(adsbygoogle=window.adsbygoogle||[]).push({})</script>",
  "script": "",
  "height": 90
}
```

### Adsterra / Monetag

Put their invoke snippet in `script` and the zone id in `zoneId`:

```json
"ad-feed-1": {
  "network": "adsterra",
  "zoneId": "1234567",
  "html": "",
  "script": "<script src=\"//pl00000.profitablecpmrate.com/abcdef.js\"></script>",
  "height": 250
}
```

## Notes

- The site does not load any ad script while the config is empty, so nothing is requested from a network until a slot is wired in.
- One slot per screen area only: do not point two slots at the same zone id.
- `ads.config.json` is fetched with no cache, so editing it takes effect on the next page load without a redeploy of `index.html`.
