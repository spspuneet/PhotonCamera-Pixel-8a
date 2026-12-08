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

## Final app concept — motion-aware exposure and joint burst planning
- Extend adaptive resolution into one automatic exposure/burst/reconstruction planner, rather than independent switches. Estimate subject motion from low-cost preview flow with confidence/occlusion checks; separately estimate camera motion from timestamp-calibrated gyro and image registration. Gyro alone cannot measure subject motion or residual OIS-corrected image displacement.
- Derive per-frame shutter bounds from predicted image-plane motion (including zoom and desired output sampling grid), then choose sensor exposure and gain jointly with the expected RAW noise model, highlight headroom, actual readout cadence and frame budget. Treat shorter exposure as a way to prevent blur, not a guarantee of increased RAW FPS; use measured SENSOR_FRAME_DURATION / timestamps and exposure limits. Respect manual exposure, anti-flicker constraints and flash compatibility.
- Maintain a compatible short-exposure ZSL pool when motion requires it, with a sharp near-shutter anchor; estimate motion before shutter rather than only after it. Extend gyro coverage to compatible pre-shutter samples only with validated timebase; existing BurstGyroRecorder, GyroExposureWindowIntegrator, MultiFrameExposurePlanner and RAW noise metadata provide starting points. Avoid preview instability from rapid exposure changes (hysteresis).
- Prefer many sharp short frames for moving indoor subjects when the resulting SNR is sufficient; allow longer exposures for static scenes, or optionally use short anchor plus longer auxiliary exposures on verified static regions. Normalize exposure, reject occlusions/ghosting and correct rolling shutter where validated; do not let long frames smear moving regions. Reuse frames for denoise and true subpixel reconstruction with local weights.
- Optimize measured sharpness/detail, noise, highlight retention and motion artifacts under capture latency, memory and thermal budgets. Additional sensor reads increase read-noise variance; total integration time and useful frame count are separate from elapsed burst time. Do not blindly increase frame count/ISO or force 50 frames in dark scenes. Stop on diminishing return; use streaming bounded fusion before raising the current 20-frame cap.
- Example experiment: 8 x 1/30 s versus 32 x 1/120 s (equal nominal 0.267 s integration, not equal burst wall time). Compare subject sharpness, static shadow SNR, exposure/ISO, flicker, actual RAW FPS, subpixel coverage, fused-frame count, memory, temperature and latency. Include stationary, moving-person, low-light and mixed-motion scenes. The 32-frame case is a future test after the frame-cap work.
- Record predicted/residual motion, shutter, ISO, frame duration, expected/actual frame count, exposure sum, motion rejection, reconstruction scale and reason codes. Auto behavior remains a roadmap item, not implemented in build 14.

Research anchors: Google HDR+ (https://research.google/blog/hdr-low-light-and-high-dynamic-range-photography-in-the-google-camera-app/), Night Sight motion metering (https://research.google/blog/night-sight-seeing-in-the-dark-on-pixel-phones/), HDR+ with Bracketing (https://research.google/blog/hdr-with-bracketing-on-pixel-phones/), Handheld Multi-Frame Super-Resolution (https://research.google/pubs/handheld-multi-frame-super-resolution/).


## Build 15 — RAW resolution preference baseline
- Build 14 on-device logs: two regular SABRE shots collected and merged all 20 frames, but the persisted requested scale, controller scale and render scale were all 1.0. Thus the source of the observed 16 MP output is upstream of rendering; exact cause of the old setting mismatch is not established.
- Make the RAW output control explicit (1x, 1.25x, 1.5x, 1.75x, 2x; preserve other already saved magnifications), distinct from JPG mode. Persist selections directly and log transaction values. Migrate absent/1x old RAW preference to the 2x test baseline; subsequent explicit 1x selection is respected. Keep native fusion, 20 frames, Lanczos/RAISR choices and scene restrictions unchanged.
- On device validate 2x JPEG dimensions, then select 1x and 2x, restart and check persistence. Watch peak memory and export time. This does not implement true multi-frame super-resolution.


## Build 16 — unified Photo settings and high-resolution export guard
- Remove the separate Professional settings page; move its complete RAW controls to Photo, including tuning scopes, merge, output scale, RAW development and sensor correction. Leave capture mode semantics and stored preferences intact.
- Build 15 measured 20 fused frames at native 16 MP, 64 MP Lanczos output, 54.86 s final JPEG, 8.54 s failed 4:4:4 and 7.31 s fallback. Conservatively bypass native 4:4:4 for HDR output with either dimension >8192; use standard JPEG/R without dropping the requested HDR gain map or output dimensions. This is an empirical guard, not a verified encoder limit; restore 4:4:4 after diagnosing and benchmarking the native path.
- Keep half-resolution gainmaps for normal sizes; use quarter-width/height for >32 MP base, yielding about 4 MP for 64 MP output. Keep existing stored half-resolution sidecars readable. Apply same sizing rule to LUT luminance and HDR sidecar. Compare highlight borders, local contrast, HDR playback and export time. This experimental change does not reduce base resolution or frame count.
- Leave exact full-resolution SDR sampling, fusion and LUT rendering unchanged; next profile tiled output, GPU-resident luminance and avoid identity LUT passes only after proving equivalence. DNG remains unchanged. True multi-frame super-resolution, adaptive exposure and 50-frame architecture remain separate work.


## Build 17 — adaptive HDR sidecar persistence
- Build 16 measured 21.16 s until JPEG completion (build 15: 54.86 s, different scenes), 5.903 s SABRE, 4.228 s RAW render, 3.206 s LUT, 1.363 s HDR gainmap, 1.078 s JPEG encode. All 20 frames, 64 MP SDR base and Ultra HDR export confirmed; DNG remained native. 4 MP sidecar generation succeeded but storage rejected geometry because its validator was still hardcoded to half resolution. This led to a later detail HDR DNG re-render (4 tiles, 2.331 s).
- Use one geometry validator in disk storage and GPU consumption, retaining legacy half-resolution geometry, adaptive quarter-resolution geometry for large bases, and existing size/fingerprint/generation checks. Add regression tests for portrait, landscape, legacy, odd dimensions and invalid mixed factors. Do not alter the fusion or rendering math. Device validation: expect RAW HDR sidecar publish success=true and no unnecessary DNG fallback; compare playback and processing latency. Further performance work will focus on avoiding duplicate LUT/full-resolution transfers and progressive motion/alignment preparation.


## Build 18 — skip identity LUT round-trip on large RAW captures
- Restrict the fast path to >32 MP live RAW HDR sidecar captures in encoded sRGB, no detail tiles, and no active baseline or creative LUT/recipe. Preserve the old upload's ARGB8888 quantization with a separate bitmap and create a unity linear RGBA_F16 luminance map. No full-size LUT GPU upload/render/readback is required for this identity case. Active effects and gallery edits use the original path. Preserve the full-resolution JPEG base, 20-frame fusion, HDR math and DNG.
- Validate with identical no-LUT and applied-LUT scenes; check `RAW identity LUT shortcut`, latency, visual parity, dimensions, HDR playback and sidecar save. Not an implementation of genuine multi-frame SR or adaptive exposure yet. The remaining full-resolution gainmap SDR upload and RAW render transfer still require work; do not claim those are removed.


## Build 19 — diagnose identity shortcut eligibility
- Build 18: 24.878 s JPEG completion, 1/15 s ISO 615, 20 fresh frames, 14.87 sensor fps, 5.812 s SABRE, 5.378 s LUT, 1.329 s gainmap, 64 MP Lanczos Ultra HDR. Sidecar persisted successfully. Identity shortcut did not run; exact failed predicate unknown.
- Log eligibility predicates; ignore non-pixel remarks and LUT intensity without a loaded LUT; allow encoded extended sRGB inputs, still require sRGB converted output. Preserve actual recipe adjustments and curves. Add regression cases. Speedup not demonstrated yet. Compare same scene; no exposure changes.


## Build 20 — reuse ordinary LUT output and motion exposure shadow planner
- For large live RAW HDR captures, when the final LUT bitmap was copied directly from the ordinary RGBA8 framebuffer, reuse that exact texture in the same EGL context for the luminance map. Preserve the previous upload for post-effect framebuffer output, detail tiles, and all other paths. Log reusedOutput; leave full RAW SDR readback and final gainmap upload unchanged. Device parity and timing are not yet verified.
- Add a pure motion-aware exposure candidate estimator and log it in shadow mode on normal RAW bursts with at least three valid fresh-frame gyro windows and realtime camera timestamp source. Estimate unstabilized output displacement using angular-rate RMS, focal pixels and requested output scale; use an experimental 1-pixel budget, shutter/ISO bounds and nominal equal-integration frame demand. This is not a measurement of subject motion, OIS residual, digital zoom crop or actual noise, and does not modify capture. Frame demand is a diagnostic, not a promise of sensor FPS or 50-frame support. Next calibrate gyro/preview flow and OIS before applying exposure decisions. Tests cover static, moving, ISO limited and invalid input. Preserve 20-frame cap and manual resolution.


## Build 21 — compact final SDR readback and bounded exposure candidate
- Build 20 measured 18.618 s shutter-to-final JPEG, 289 ms identity LUT, 617 ms gainmap, 5.885 s fusion, 1.984 s full-resolution SDR materialization (513,744,896 bytes). Gyro 20/20, ideal 4.985 ms ISO 3652 and 134 frames; not feasible under the intended 50-frame budget.
- Experimental compute-only RGBA8 readback for neutral, unframed, live stacked RAW HDR auto-save captures above 32 MP using Lanczos. Pack finalized encoded SDR directly to 4 bytes/pixel; preserve half-float render textures, HDR reference, DNG and fusion. Avoid the large half-float transfer buffer on this path; fall back to half-float readback on failure. Earlier final quantization is NOT guaranteed bit-identical to Android conversion; compare color, gradients, highlights, HDR and JPEG before adopting. Active LUTs retain the original path.
- Fit the ideal shadow-mode exposure estimate to a 50-frame target and sensor ISO bound, preserving nominal integration rather than demanding infeasible one-pixel blur. Build 20 example: ~1/75 s, ISO 1368, 50 frames, ~2.67 px unstabilized. Diagnostic only; actual cap remains 20; no OIS/subject-motion model. Added budget tests; device validation pending.


## Build 22 — first experimental finer-grid SABRE reconstruction
- Build 21 compact SDR path confirmed: 256,872,448 bytes, 1.499 s materialization, 18.120 s JPEG completion, 20 frames (7 cached), 6.748 s SABRE. Visual sample acceptable, not a controlled comparison.
- Enable a 1.25x aligned RAW RBF merge grid (5780x4340, 25.0852 MP) for Pixel 8a full-field Bayer 4624x3472 captures requesting 2x Lanczos, at least eight NORMAL frames, all ISO 1–200 and exposure <=1/60 s. This is an experimental selection heuristic, not adaptive motion/phase selection. Other captures remain native. Keep source CFA sampling, optical flow, covariance and rejection on their existing coordinate grids; change the accumulation and normalization extents, then use direct RGB resolve with lens shading and camera-domain gain removal instead of applying a synthetic Bayer parity to the finer grid. Use residual 1.6x display scaling so the full-field JPEG remains 9248x6944. The experimental LinearRaw DNG is 5780x4340; noise propagation still uses the classic approximation. Pre-consumption allocation/link failures fall back to native; failures later in the pipeline may still abort the shot.
- This is genuine multi-frame resampling onto a finer grid, not evidence of 25 MP independent optical detail. Direct RGB resolve may change color, aliasing and noise, and the greater grid can cost more latency/memory. Validate same scene versus native/stock, with high-frequency targets, repeated texture, saturated highlights, gradients, DNG replay and HDR; measure fusion and memory. Add phase diversity confidence and tiled reconstruction before raising the grid to 2x or frame cap to 50. Keep the proven native path for 1x and other capture modes.


## Build 23 — SABRE scratch lifetime
- Reuse existing sequential GLES texture arena for SABRE temporal frame preparation, alignment and rejection. Preserve frame count, precision, merge parameters and fine-grid output. Reclaim frame-only resources before normalization and wait at phase boundaries before allocating the next large target. Log estimated released/retained texture bytes and GPU wait. Device peak PSS and latency need verification; camera burst buffers and final HDR output allocations are not changed in this build.


## Build 24 — adaptive ZSL memory pressure
- Preserve the requested burst count and exposure selection; limit speculative pre-shutter RAW history to min(384 MiB, one quarter of Android's available memory above its low-memory threshold), minus the estimated outstanding non-preview capture leases/reservations. On low memory, stop retaining speculative frames. Existing shutter top-up or normal fresh capture remains responsible for missing frames. Trim old cache entries even when the incoming frame cannot fit; clear unselected history immediately after shutter selection. Sample system memory at most twice a second on the camera handler. Log selected/discarded history and pressure limit at shutter, and retain SABRE phase-release diagnostics. Unit tests cover budget arithmetic. This is a cache policy, not streaming fusion: capture still collects the entire requested burst and the 50-frame target is not yet enabled. Device memory/latency and ZSL hit rate require measurement.


## Build 25 — bounded SABRE normalization and readback strips
- Target the October 2024 SGCAM reference photos (texture fidelity, low noise and natural fine detail, not JPEG dimensions alone). Use 4 MiB-budget full-width strips for R-weight normalization scratch. Read the correct global source row, use global normalized coordinates for GB weight and coverage, and preserve the original half-float blend equation and accumulation precision. Banded RGB16 readback likewise caps temporary RGBA16UI CPU scratch at 4 MiB for Pixel-sized images; the full destination and final GPU texture still exist. At native 16 MP the R-weight scratch drops from 32.1 MB to at most 4.2 MB and at the 25 MP fine grid from 50.2 MB to at most 4.2 MB. Full-size 8-byte readback scratch drops from 128.4 MB / 200.7 MB to at most 4.2 MB when CPU readback is used. Live GPU handoff does not use that CPU readback. Added unit tests for strip coverage and budget. This is not yet tiled accumulation, streaming capture, or 257 MP export. Validate GPU shader parity, strip seams, latency and peak memory on device.


## Build 26 — urgent Ultra Night v1
- Rename the existing Night mode in English and upgrade the RAW path to a 20-frame burst within the currently tested reader ceiling. Enable stacking at shutter even if normal Photo stacking was off; preserve explicit output scale. Auto Night (non-Live Photo) takes a fresh burst rather than locking to a preview ZSL anchor. In compatible same-exposure rear RAW captures with auto exposure, no flash, no bracket and no explicit minimum-shutter override, use a lower-gain plan for ISO >=400: at most twice AE exposure and no extension past 100 ms, preserving the metered exposure product. Existing optical flow, rejection and HDR development remain. The limit is conservative but not a measured subject-motion or gyro predictor; motion blur, exposure accuracy, highlights, tone mapping, capture time and RAM require device testing. Manual exposure, explicit bracketing, Live Photo and unsupported camera paths retain existing policies. This is not yet tripod/astro or a 50-frame streaming night pipeline. Added planner tests and exported Night diagnostics.


## Build 27 — upstream SABRE local noise strength (stage 1)
- Port upstream bjzhou/PhotonCamera commit 562cf8a8fc261dadf8cfbe4a2347ca1a1002c317, including shader variance moments, local Q8 variance readback and FinishRaw consumption. Preserve sequential scratch reuse and banded normalization. Queue the strength map before the pre-normalize resource handoff, retaining only the readback buffer. Restrict the new map to native-grid SABRE: the experimental finer RGB grid requires a separately validated quarter-output-grid mapping. Preserve existing global model there, as well as prior sharpening choices. Upstream 1.29.3 LTM, ML AE, portrait and editing changes are not included in this stage. Device test required.
