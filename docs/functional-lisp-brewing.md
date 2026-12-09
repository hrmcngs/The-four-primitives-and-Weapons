# Minecraftの醸造ロジックを組み込みLispで動かす

JavaはMinecraftの情報を読む・結果をワールドへ適用する境界を担当し、探索・選別・火力・醸造条件・燃料計算は `cauldron.lisp` に置きます。外部プロセスやshellを起動せず、MOD内の評価器で実行します。

対象ファイルは `src/main/resources/data/the_four_primitives_and_weapons/brewing/cauldron.lisp` です。データパックの同じパスを上書きし、`/reload` で差し替えられます。

```mermaid
flowchart LR
  MC[Minecraftの登録先・状態] --> H[Javaの小さな問い合わせ関数]
  H --> L[Lispで走査・選別]
  L --> R[反応一覧を構築]
  R --> J[検索表・JEI]
  H --> P[Lispで火力・条件・消費量を計算]
  P --> A[Javaで型・残量を確認して適用]
```

## 1. Javaが提供する操作を小さくする

以前の `(import-brewing-recipes)` はJavaが一覧を完成させて返していました。その関数は廃止し、次の問い合わせへ分解しました。

| Lispの関数 | Javaが返す事実 |
| --- | --- |
| `(registry-page "item" offset)` | 登録アイテムIDの一覧。最大512件 |
| `(registry-page "potion" offset)` | 登録ポーションIDの一覧。最大512件 |
| `(brewing-ingredient? item-id)` | Forgeの醸造登録先がその材料を認識するか |
| `(brewing-output potion-id item-id)` | 醸造登録先へ問い合わせた結果の情報 |

`brewing-output` は `(出力アイテムID 個数 ポーションID 標準NBTか)` というリストを返します。標準NBTとは、そのポーションIDだけを指定した通常の瓶と一致することです。ここでJavaは大釜で利用するかどうかを決めません。スプラッシュ化、同じポーションへの変化、特殊NBTなどの扱いはLispで決めます。

登録先へのアクセスは読み込み時だけ許可します。プレイ中の醸造では、できた検索表と保存した関数だけを使います。

## 2. 再帰と高階関数で登録先を読む

標準プログラムの `select` は、条件関数を引数として受け取ります。

```lisp
(define (select predicate values)
  (fold (lambda (selected value)
          (if (predicate value) (append selected (list value)) selected))
        (list) values))
```

`fold` の第1引数は「今まで選んだ一覧」と「次の値」から新しい一覧を返す関数です。条件を満たす値だけを追加することで、選別の処理をLisp内に書けます。

`registry-select` はページを読み、`select` で選別し、次のページへ再帰します。最後は空のページになるため終了します。

```lisp
(define ingredients (registry-select "item" brewing-ingredient? 0))
```

材料名を手書きせず、既存の醸造台が認識する材料を集めています。`registry-each` は同じページ処理を使い、各ポーションに `import-potion` を適用します。MODが増えても、その登録先を読みます。

## 3. 反応の選別もLispで決める

```lisp
(define (usable-result? input output)
  (and (equal? (nth output 0) "minecraft:potion")
       (= (nth output 1) 1)
       (not (equal? (nth output 2) "minecraft:empty"))
       (not (equal? (nth output 2) input))
       (nth output 3)))
```

通常の飲用ポーションが1本でき、種類が変わり、追加NBTがない場合だけ採用します。`import-potion` は材料ごとに出力を問い合わせ、この関数を通った結果を `recipe` で登録します。そのときの `lambda` は外側の `input` を覚えるクロージャです。

反応を登録する表記は残っていますが、標準プログラムには「砂糖なら俊敏」のような材料表を持ちません。内容は既存の登録先から取得します。

## 複数具材から反応の順序を探す

`on-plan` に、原液のポーションIDと具材IDの一覧を受け取る関数を登録します。`reaction-result` は読み込み済みの反応表を問い合わせるだけで、Minecraftの登録先を再走査しません。

標準の `plan-reactions` は、具材を1個選んで反応後のポーションを求め、残りの具材で再帰します。各候補から続く反応を探索し、使える具材が最も多い順序を選びます。全部を使い切る必要はありません。このバックトラックにより、水に砂糖を先に使って「ありふれたポーション」になってしまう順番を避け、ネザーウォート→砂糖→レッドストーンという順序を発見できます。

使用する具材IDの順序を返し、反応がなければ空のリストを返します。Javaは同じ具材を二重に使っていないことと、各反応が存在することを確認します。選ばれなかった具材は未混合で保存し、取り出せる状態を保ちます。投入時点で完全な反応順がなくても、登録された醸造材料は受け付けます。探索のロジックはLispにあります。

具材は最大8個です。探索も実行時の評価上限に従い、上限に達した追加は消費せず拒否します。投入中の一覧と混合済み状態を保存し、加熱が完了したらLispが選んだ反応列を最終結果まで一括で適用します。Java側は各反応の条件と燃料の合計を先に検証し、液体・具材・燃料をまとめて変更します。途中の奇妙なポーションだけを残すことはありません。途中で具材を追加した場合は混ぜ直します。

## 4. 火力の意味をLispで定義する


```lisp
(on-heat
  (lambda (source)
    (if (burner-burning? source) 2
        (if (or (fire? source) (magma? source) (lava? source) (campfire-lit? source))
            1 0))))
```

Javaは真下のブロックが炎・マグマ・溶岩・点火中の焚き火か、バーナーが燃焼中かを読みます。どれを火力何として扱うかはこの関数が決めます。例えば `(magma? source)` を式から外せば、Javaを変更せずマグマによる加熱を無効にできます。

`on-heat` を定義しないプログラムでは火力0です。戻り値は0〜2に制限します。

## 5. 関数を合成して醸造条件を作る

```lisp
(define (all-rules rules)
  (lambda (ctx)
    (fold (lambda (passed rule) (and passed (rule ctx))) true rules)))

(define can-brew?
  (all-rules
    (list mixed?
          (lambda (ctx) (>= (heat-ticks ctx) 60))
          (lambda (ctx) (>= (heat ctx) (required-heat ctx)))
          (lambda (ctx) (>= (fuel ctx) (batch-cost ctx))))))
```

`all-rules` は条件関数の一覧を受け取り、まとめた条件関数を返します。返された関数は `rules` を覚えています。`and` は短絡評価なので、途中で失敗したら後の条件を呼びません。

例えば一覧へ次の関数を追加するだけで、2本分以上の液量を必要にできます。

```lisp
(lambda (ctx) (>= (volume ctx) 2))
```

標準プログラムにはこの追加条件を入れていないため、水1本分から作れます。

燃料計算もLispです。

```lisp
(define (batch-cost ctx)
  (if (= (heat ctx) 2) (ceil (/ (volume ctx) 2)) 0))
```

バーナーなら1〜2本分で燃料1、3本分で燃料2。通常の熱源なら0です。除数を3へ変更すれば、満杯でも燃料1になります。

最後に、合成した関数を実際の醸造へ接続します。

```lisp
(on-brew
  (lambda (ctx)
    (when (can-brew? ctx)
      (accept (batch-cost ctx)))))
```

## 6. 混ぜる・加熱する過程も関数で進める

投入した具材は未完成の状態として保存します。まだ液体や色を変更せず、Lispへ混ぜた回数と経過した加熱時間を渡します。

```lisp
(define mixed? (lambda (ctx) (>= (stirs ctx) 3)))
(on-process
  (lambda (ctx)
    (if (and (mixed? ctx) (>= (heat ctx) (required-heat ctx)))
        (if (< (heat-ticks ctx) 60) (+ (heat-ticks ctx) 6) 60)
        0)))
```

既存の6tick間隔の更新でこの関数を呼び、返った時間を保存します。混ぜていない、または火がない場合は0に戻します。`can-brew?` に `mixed?` と「加熱60tick以上」の条件を加えているため、その両方を満たすまで色は変わりません。

混ぜる回数の3や加熱時間の60を変更すれば、Javaを変更せず工程を調整できます。`on-process` の結果は0〜12000tickに制限します。素材の消費は投入時に1回だけ、燃料の消費・液体の変更は完成時に1回だけ行います。

`(on-mixed mixed?)` は、具材が溶けたと判断する条件を登録します。混合が完了すると、まだ加熱前でも具材の表示を消し、具材ごとに混合済みの回数を保存します。追加投入で全体の回数をリセットしても、先に混ざった具材は再表示されません。加熱判定では、その反応の具材が混ざったときの回数を引き継ぎます。

`CauldronStirMotion` は開始時刻・停止時刻・開始角度から回転を求める純粋な値オブジェクトです。連打では停止時刻だけを延ばし、停止後の再開は現在角度を新しい開始角度にします。具材追加による回数リセットとアニメーションは分離します。描画とサーバーのカーソル判定は、同期した同じ状態から角度を計算します。

未混合の具材だけをカーソルで回収できます。表示位置とサーバーのレイ判定は `CauldronIngredientLayout` で共通化し、クライアントから具材番号を送って回収する方式は使いません。サーバーが視線と操作距離から対象を選び、実際に保存した1個を返します。混合済みの具材を再び取り出して複製することはできません。

棒の取り付け・取り外し、操作による回数の記録、保存・同期・回転の描画はJavaのホスト側です。工程の完成条件と時間の進め方はLisp側です。

## 7. マクロで評価する順序を決める


```lisp
(defmacro when (condition body)
  (list (quote if) condition body nil))
```

`when` は未評価の式を受け取り、`if` の構文を生成します。条件が偽なら本体を評価しません。普通の関数にすると本体が先に評価されるため、この動作にはマクロが必要です。

この処理系は小さなLispのサブセットで、引用は `(quote ...)` と書きます。Common Lisp全体の実装ではありません。

## Javaに残す処理とその理由

- 登録先・ブロック・ItemStackへのアクセス：MinecraftのAPIと接続するため。
- 構築した反応の検索表とJEI同期：醸造のたびに全登録先を走査しないため。
- 保存、具材・燃料の消費、棒の着脱・回転、液体・表示・音・粒子の更新：ワールドへの適用をまとめるため。
- 型・数値範囲・最低火力・燃料残量の最終確認：壊れたスクリプトでも途中まで消費しないため。
- 炎の接触ダメージ、点火期限、燃料補充：現在はバーナーブロックのJava実装。ここはまだLisp化していません。

Lispはワールドを直接変更せず、判定と消費量を返します。Javaが成立を確認してから適用します。Javaにもゲーム仕様に関わる処理は残るため、「MOD全体をLispだけで実装した」とは説明しません。

読み込み時は1,048,576評価ステップ、実行時は1関数あたり4096ステップまで。呼び出し深さ48、リスト512要素、反応256件という上限があります。大きすぎる登録先や無限再帰で上限に達した場合は読み込みを拒否して前のプログラムを保持します。共通環境はロード後に凍結し、呼び出しごとの変数は分離します。

## 手書きで試す順番

1. `select` を書き、条件関数と一覧を渡す。
2. `registry-select` と `registry-each` で、ページ処理の終了条件を追う。
3. `usable-result?` を変更し、反応の採用条件が変わることを確認する。
4. `on-heat` のマグマ条件を外し、熱源の動作を変更する。
5. `all-rules` に液量の条件を加える。
6. `batch-cost` の除数を変更する。

いずれもLispを編集して `/reload` します。記事では「ホストが事実を渡す → Lispが意味を決める → ホストが結果を適用する」の順に説明すると、データ形式としてのS式との違いを実例で示せます。

検証コマンド：

```sh
bash sh/test/test-brewing-lisp.sh
bash sh/test/test-cauldron-jei.sh
bash sh/test/test-cauldron-stir-motion.sh
bash sh/test/test-cauldron-brewing.sh
```

単体テストはページ走査・関数・クロージャ・マクロ・Lispだけの火力変更を確認します。Forgeサーバーのテストはバニラの反応との一致、Forge追加レシピの取得、特殊NBTの除外、水1本分の醸造、燃料不足時の非消費、JEIへ送る一覧を確認します。JEIの実画面は別途クライアントでの確認が必要です。

実際の操作まで確認する場合は `bash sh/test/test-cauldron-system.sh` を使います。クライアント側はForgeの入力イベントから通常のブロック使用パケットを送り、専用の統合サーバーで結果を検証します。イベントを手動で投稿するテストでは分からない、描画と視線判定のずれ、材料投入と棒の使用の競合、オフハンドの二重動作を検出します。テスト用エージェントは通常のMODには含めません。
