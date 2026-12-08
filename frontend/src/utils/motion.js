/*!
 * Motion helpers and the Vue controls in components/moments are adapted from
 * https://github.com/guanmo-ai/ui-moments/tree/a82d4693/gallery/originals
 * (interaction.mjs, index.html, inputs.html and actions.html).
 * Copyright (c) 2026 guanmo-ai
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

export function motionEnabled() {
  return (
    typeof window !== 'undefined' &&
    !window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
  )
}

export function rubberBand(value, min, max, limit = 28) {
  const edge = Math.min(max, Math.max(min, value))
  const excess = (value - edge) * 0.35
  return edge + excess / (1 + Math.abs(excess) / limit)
}

export function springValue(initial, paint, enabled = motionEnabled) {
  let value = initial
  let frame

  function stop() {
    if (frame !== undefined) {
      cancelAnimationFrame(frame)
      frame = undefined
    }
  }

  function set(next) {
    stop()
    value = next
    paint(next)
  }

  function to(target, velocity = []) {
    stop()
    if (!enabled() || typeof requestAnimationFrame !== 'function') {
      set(target)
      return
    }

    const from = value
    const start = performance.now()

    function tick(now) {
      const time = Math.max(0, now - start) / 1000
      if (!enabled() || time >= 0.48) {
        set(target)
        return
      }

      const decay = Math.exp(-15 * time)
      const cosine = Math.cos(13 * time)
      const sine = Math.sin(13 * time)
      value = target.map((end, index) => {
        const distance = from[index] - end
        const speed = Math.min(1100, Math.max(-1100, velocity[index] ?? 0))
        return end + decay * (distance * cosine + ((speed + 15 * distance) / 13) * sine)
      })
      paint(value)
      frame = requestAnimationFrame(tick)
    }

    frame = requestAnimationFrame(tick)
  }

  return {
    get value() {
      return value
    },
    set,
    to,
    stop,
  }
}
