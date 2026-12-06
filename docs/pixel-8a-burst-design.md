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
