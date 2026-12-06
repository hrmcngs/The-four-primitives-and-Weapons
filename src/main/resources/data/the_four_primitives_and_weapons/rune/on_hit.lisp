;; A small Lisp DSL, not full Common Lisp. Recompile with /reload.
;; Dry target: mark wet for 100 ticks (5 seconds).
;; Wet target: multiply post-armor damage by 1.5 and consume the rune's wet mark.
;; Rain/water also count as wet, and naturally remain wet after discharge.
(on-hit
  (if (wet? target)
      (discharge 1.5)
      (soak 100)))
