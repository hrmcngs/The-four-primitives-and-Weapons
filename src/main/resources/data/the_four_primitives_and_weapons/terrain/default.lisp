;; Height samples are the first air Y above each solid ground column.
;; Formulas are evaluated only on a command or a natural-generation attempt.
(define ordered (sort heights))
(define count (length ordered))
(define low (nth 0 ordered))
(define high (nth (- count 1) ordered))
(define spread (- high low))
;; Preserve the NBT shape: reject steep sites, place at the highest sample,
;; and support lower columns with a foundation rather than warping the model.
(rule fits (<= spread 4))
(rule floor-y high)
;; Probability per eligible attempt, not per registered building.
(rule spawn (< roll 0.02))
;; Per-column fill only: level terrain gets 0 extra foundation blocks.
;; ground-y is the first air Y above this column's ground.
(rule foundation-depth (max 0 (- floor-y ground-y)))
