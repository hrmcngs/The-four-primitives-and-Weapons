;; Same seed + same rules + same generator version => same layout.
;; 16-block grid cells; room dimensions must be integers in [3,13].
(define room-count 12)
;; Random odd widths: 5, 7, 9, 11.
(rule room-width (+ 5 (* 2 (rand-int 0 3))))
(rule room-depth (+ 5 (* 2 (rand-int 0 3))))
;; Choose from currently empty cells adjacent to existing rooms.
(rule next-cell (rand-int 0 (- frontier-count 1)))
;; In NBT mode, choose a template instead of calculating dimensions.
(rule room-template (rand-int 0 (- template-count 1)))
