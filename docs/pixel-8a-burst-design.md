# Pixel 8a computational RAW burst design

Goal: automatically select up to 50 useful frames per shot, with zero-shutter-lag reference capture, quality-driven motion rejection, and bounded memory. Fifty is an architecture target, not the current supported maximum.

## Build 12
- Existing automatic format selection already prefers packed RAW12/RAW10 before RAW_SENSOR when advertised.
- Reference sharpness measurement reuses one native unpack buffer instead of creating per-frame persistent uint16 copies. Preview-owned copies remain untouched.
- ZSL retention accounts for packed camera payload plus possible uint16 preview expansion and uses an independent 384 MiB conservative cache budget. Existing compatible-frame/top-up logic remains.
- Capture logs include actual collected frame count, cached/fresh split, reader format, collection duration and sensor timestamp span. Span FPS is not a guaranteed sustained stream rate.
- Existing 20-frame cap remains until acquisition and fusion are validated.

## Next stages
1. Measure raw packing, camera delivery, preview and fusion latency, PSS and thermal headroom. Compare RAW10/RAW_SENSOR output quality and runtime.
2. Separate capture ownership from reconstruction: recycle ImageReader slots by moving selected frames into bounded packed storage; avoid persistent unpacked copies. Maintain precise frame metadata.
3. Freeze per-shot automatic frame plan using exposure, motion, desired resolution, memory and thermal budgets. Preserve latest sharp ZSL anchor; acquire compatible post-shutter frames as needed. Use motion-aware weighting and early stop on diminishing returns.
4. Reconstruct progressively with bounded GPU tiles/accumulators; validate alignment, saturation, noise and texture. Do not assume 50 camera buffers can coexist safely.
5. Expand tested limit gradually, targeting 50 when conditions justify it. No root, ADB or privileged services.

## Build 13 — measured performance and detail trial
- Build 12 actual 1x test: 10 RAW10 frames, 7 cached, 3 fresh, 254 ms collection, 3813 ms SABRE, 8.66 s JPEG saved. Source: user-supplied 17:03:41 log export, 2026-12-06.
- Reuse native RAW unpack staging in fusion and reference signal measurement; preserve exact sample values. Existing per-frame lease release is unchanged. Record allocation count and cumulative unpack/upload wall time.
- Dedicated bounded capture-performance history exported with general logs; current process only, chronological, no new permissions.
- Experimental bundled luma NR multiplier 1.0 -> 0.8, with chroma/sharpen unchanged. Explicit user overrides remain. Compare matched native-resolution JPEGs and noise before changing the reconstruction kernel.
- Keep 20-frame limit. Gyro prealignment, true SR, direct GPU packed unpack, and optional DNG storage require separate implementation/validation.


## Build 14 — manual settings baseline
- Freeze persisted RAW display scale at shutter; reconcile controller shot state and render scale. Regular RGB RAW supports 1–2x; Night, Portrait and dedicated Ultra HD remain native until their paths are validated. Disable pinned RAISR when the shot explicitly requires native output.
- Default common frame count 20, with user/lens overrides preserved. Log common, camera, sensor scope, requested scale, planned count, admitted/merged count and saved dimensions. Current limit remains 20; verify peak memory and latency on device.
- Regression tests cover regular and restricted output scale. Final-image RAISR/Lanczos resampling is not proof of true multi-frame high-resolution reconstruction.

## Final app concept — adaptive resolution and burst allocation
- Add Auto resolution alongside manual 1x–2x. Before shutter, estimate scene texture, noise/SNR, exposure, motion/gyro, zoom, focus, ZSL quality and thermal/memory budget; choose a bounded initial frame plan.
- During fusion measure subpixel phase coverage, spatial alignment confidence, motion rejection, and incremental texture/noise gains. Use common frames jointly for denoise and detail; prefer native resolution when noise or motion dominates, 1.25–1.5x for mixed confidence, and up to 2x only with sufficient evidence. Preserve regions with unreliable motion via native-grid fallback; no invented detail.
- Stop capture when measured marginal gain is low; up to 50 only after streaming tile accumulation and memory validation. Freeze a stable per-shot output grid at the reconstruction decision, report actual dimensions and reasons. Validate genuine detail on matched crops/resolution charts versus native, Lanczos and RAISR baselines; benchmark heat, memory, processing latency and motion artifacts.
- Keep manual overrides for reproducible benchmarking; no automatic selection is implemented in build 14.
