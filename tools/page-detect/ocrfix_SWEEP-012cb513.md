# Quran page identification from bad OCR — measured

## What this is

`pageid_lib.py` identifies which of the 604 mushaf pages a photographed page is, from
OCR text that is mostly wrong. It scores every page and then either answers or refuses.

- Reference: the 604 Uthmani mushaf pages (fetched from api.alquran.cloud, cached in
  `/tmp/quran_full.json`; 6236 ayahs, average 543 letters per page).
- Text normalisation: keep Arabic-block characters only, strip every diacritic
  (U+0610-061A, U+064B-065F, U+0670, U+06D6-06ED). Marks carry no identifying signal
  once OCR has mangled them.
- Score: **containment** = share of the OCR's character 3-grams that also occur on that
  page. Jaccard is also reported but not used for the decision: Jaccard collapses when
  the OCR is short (a 2-line crop against a 500-letter page scored 0.43 containment and
  near-zero Jaccard).
- Decision rule: `unknown` if fewer than 40 OCR trigrams or top containment < 0.25;
  `ambiguous` if top1/top2 containment ratio < 1.30; otherwise `confident`, and only
  then does it return a page number.

## Test setup

The OCR that feeds the identifier is the worst kind: PaddleOCR `arabic_PP-OCRv5_mobile_rec`
(8 MB, recognition head only, no detector, projection-profile line segmentation) on a
rendered page degraded to look photographed (perspective warp, shadow gradient, gaussian
noise, blur, contrast drop, optional rotation). At medium degradation the OCR gets about
6 percent of words letter-correct.

Three degradation levels: medium (noise 7, blur 0.8), heavy (noise 14, blur 1.4, 1.5 deg
rotation), extreme (noise 22, blur 2.0, 3 deg rotation). Eight pages across the mushaf at
each level, plus a line-count ablation on page 100.

## Results

| test | rank | top1 contain | top2 contain | ratio | OCR grams | decision | page returned |
|---|---|---|---|---|---|---|---|
| page 3 / medium | 1 | 0.351 | 0.207 | 1.7 | 271 | confident | 3 |
| page 3 / heavy | 1 | 0.532 | 0.243 | 2.19 | 173 | confident | 3 |
| page 3 / extreme | 1 | 0.660 | 0.265 | 2.49 | 147 | confident | 3 |
| page 50 / medium | 1 | 0.287 | 0.144 | 2.0 | 181 | confident | 50 |
| page 50 / heavy | 1 | 0.470 | 0.211 | 2.23 | 166 | confident | 50 |
| page 50 / extreme | 1 | 0.567 | 0.260 | 2.18 | 127 | confident | 50 |
| page 100 / medium | 1 | 0.389 | 0.210 | 1.85 | 229 | confident | 100 |
| page 100 / heavy | 1 | 0.468 | 0.213 | 2.19 | 169 | confident | 100 |
| page 100 / extreme | 1 | 0.539 | 0.240 | 2.24 | 154 | confident | 100 |
| page 200 / medium | 1 | 0.384 | 0.153 | 2.52 | 203 | confident | 200 |
| page 200 / heavy | 1 | 0.352 | 0.233 | 1.51 | 159 | confident | 200 |
| page 200 / extreme | 1 | 0.599 | 0.312 | 1.92 | 192 | confident | 200 |
| page 300 / medium | 1 | 0.347 | 0.146 | 2.37 | 274 | confident | 300 |
| page 300 / heavy | 1 | 0.503 | 0.175 | 2.87 | 171 | confident | 300 |
| page 300 / extreme | 1 | 0.640 | 0.193 | 3.31 | 150 | confident | 300 |
| page 400 / medium | 1 | 0.360 | 0.196 | 1.84 | 225 | confident | 400 |
| page 400 / heavy | 1 | 0.507 | 0.240 | 2.11 | 146 | confident | 400 |
| page 400 / extreme | 1 | 0.689 | 0.274 | 2.52 | 106 | confident | 400 |
| page 500 / medium | 1 | 0.399 | 0.196 | 2.04 | 281 | confident | 500 |
| page 500 / heavy | 1 | 0.510 | 0.223 | 2.29 | 157 | confident | 500 |
| page 500 / extreme | 1 | 0.462 | 0.209 | 2.21 | 182 | confident | 500 |
| page 600 / medium | 1 | 0.339 | 0.175 | 1.94 | 177 | confident | 600 |
| page 600 / heavy | 1 | 0.325 | 0.325 | 1.0 | 40 | ambiguous | 600 |
| page 600 / extreme | >5 | 0.261 | 0.261 | 1.0 | 23 | unknown | 246 |
| lines1 | >5 | 0.348 | 0.304 | 1.14 | 23 | unknown | 163 |
| lines2 | >5 | 0.429 | 0.429 | 1.0 | 7 | unknown | 400 |
| lines3 | 2 | 0.318 | 0.295 | 1.08 | 44 | ambiguous | 99 |
| lines5 | >5 | 0.308 | 0.277 | 1.11 | 65 | ambiguous | 271 |
| lines8 | 1 | 0.384 | 0.219 | 1.75 | 219 | confident | 100 |
| lines12 | 1 | 0.389 | 0.210 | 1.85 | 229 | confident | 100 |

- 24 of 30 runs were `confident`, and **every one of those returned the true page at rank 1**.
- 6 runs refused (4 `unknown`, 2 `ambiguous`). In none of them did the identifier return a
  wrong page. The refusal cases are the ones with almost no evidence: page 600 (the last,
  short page) at heavy and extreme degradation, and crops of 1, 2, 3 and 5 lines.
- Separation is clean: the lowest ratio among confident answers is **1.51**, the highest
  among refused answers is **1.14**. The 1.30 threshold sits inside that empty gap.

## Where it breaks

Below about 8 lines of legible page, the identifier stops being confident, and correctly
so. With 3 lines of page 100 the true page was rank 2 and the ratio 1.08; with 5 lines the
true page was not even in the top 20. A partial photo of a page cannot be identified from
text alone at this OCR quality; the app must ask for the full page rather than guess.

## Model fallback (ambiguity only)

`fallback.py` calls a model **only** when the identifier returns `ambiguous` or when there
is enough text but no confident winner. The model sees the OCR text and the top 20
candidates (page number, surah name, first five words) and may answer only with a page
number from that list or `null`. It never writes text, and any answer outside the candidate
list is rejected in code.

Measured on the two ambiguous cases where the true page was in the candidate list:
- 3-line crop of page 100 (true page at candidate rank 2): model answered `{"page": 100}` —
  correct.
- page 600 heavy (true page at candidate rank 1): model returned empty content after
  burning 6000 tokens on internal reasoning (`reasoning_tokens: 5999`) — no answer.

So the fallback is useful but not reliable as built, and must fail closed: if the model
does not return a valid page number, the app should ask for a better photo, never show a
page the identifier did not confirm.

## Caveats

1. The test pages are **rendered pages with simulated degradation, not phone photos**.
   Real photos add curvature, dust, shadow edges, bleed-through and finger occlusion. The
   identification margin here is 1.5x to 3.3x, which is comfortable, but it is not measured
   on real photographs yet.
2. Thresholds (40 grams, 0.25 containment, 1.30 ratio) were fitted on these 30 runs. That
   is a small sample and it is fitted on the same data it is evaluated on. Re-fit them on
   real photos before shipping; the numbers above only show the rule has a wide empty gap
   to sit in.
3. One mushaf layout only. A photo of a mushaf with different page boundaries maps to a
   *content* range, not to this page number, and the identifier will pick the page whose
   text best matches, which may be off by one. Test against the layouts the app ships.
4. All numbers come from the recognition head alone, no detector. A real detector will
   raise the OCR quality and widen every margin here.
