; The host exposes facts. Enumeration, selection, heat and batch rules run here.
(cauldron-brewing
  (defmacro when (condition body)
    (list (quote if) condition body nil))

  ; Higher-order collection code, with paged input to bound memory use.
  (define (select predicate values)
    (fold (lambda (selected value)
            (if (predicate value) (append selected (list value)) selected))
          (list) values))

  (define (registry-each kind action offset)
    (let ((page (registry-page kind offset)))
      (when (> (length page) 0)
        (seq (for-each action page)
             (registry-each kind action (+ offset (length page)))))))

  (define (registry-select kind predicate offset)
    (let ((page (registry-page kind offset)))
      (if (= (length page) 0)
          (list)
          (append (select predicate page)
                  (registry-select kind predicate (+ offset (length page)))))))

  ; Ask the existing brewing registry; never duplicate vanilla recipe materials.
  (define ingredients (registry-select "item" brewing-ingredient? 0))

  ; Probe fields: output item, count, potion ID, canonical (no extra output NBT).
  (define (usable-result? input output)
    (and (equal? (nth output 0) "minecraft:potion")
         (= (nth output 1) 1)
         (not (equal? (nth output 2) "minecraft:empty"))
         (not (equal? (nth output 2) input))
         (nth output 3)))

  ; A returned function captures the input potion for all ingredient probes.
  (define (import-potion input)
    (when (not (equal? input "minecraft:empty"))
      (for-each
        (lambda (ingredient)
          (let ((output (brewing-output input ingredient)))
            (when (usable-result? input output)
              (recipe input ingredient (nth output 2)))))
        ingredients)))
  (registry-each "potion" import-potion 0)

  ; Use the longest available reaction chain. Extra materials stay recoverable.
  (define (remove-at values index)
    (if (= index 0) (rest values)
        (append (list (first values)) (remove-at (rest values) (- index 1)))))
  (define (plan-reactions input materials)
    (best-reaction input materials 0 (list)))
  (define (best-reaction input materials index best)
    (if (or (>= index (length materials)) (= (length best) (length materials))) best
        (let ((ingredient (nth materials index)))
          (let ((result (reaction-result input ingredient)))
            (let ((candidate (if result
                                 (append (list ingredient) (plan-reactions result (remove-at materials index)))
                                 (list))))
              (best-reaction input materials (+ index 1)
                (if (> (length candidate) (length best)) candidate best)))))))
  (on-plan plan-reactions)

  ; Java supplies block facts; this function assigns their gameplay meaning.
  (on-heat
    (lambda (source)
      (if (burner-burning? source) 2
          (if (or (fire? source) (magma? source) (lava? source) (campfire-lit? source))
              1 0))))

  ; Compose predicates into a reusable condition function (a lexical closure).
  (define (all-rules rules)
    (lambda (ctx)
      (fold (lambda (passed rule) (and passed (rule ctx))) true rules)))

  (define (batch-cost ctx)
    (if (= (heat ctx) 2) (ceil (/ (volume ctx) 2)) 0))

  ; Heating begins only after mixing. Removing heat resets the boiling timer.
  (define mixed? (lambda (ctx) (>= (stirs ctx) 3)))
  (on-mixed mixed?)
  (on-process
    (lambda (ctx)
      (if (and (mixed? ctx) (>= (heat ctx) (required-heat ctx)))
          (if (< (heat-ticks ctx) 60) (+ (heat-ticks ctx) 6) 60)
          0)))

  (define can-brew?
    (all-rules
      (list mixed?
            (lambda (ctx) (>= (heat-ticks ctx) 60))
            (lambda (ctx) (>= (heat ctx) (required-heat ctx)))
            (lambda (ctx) (>= (fuel ctx) (batch-cost ctx))))))

  (on-brew
    (lambda (ctx)
      (when (can-brew? ctx)
        (accept (batch-cost ctx)))))
)
