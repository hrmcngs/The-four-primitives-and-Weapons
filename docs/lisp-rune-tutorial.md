# Lispで命中時の能力を書く：第1段階

この実装は「相手が濡れていれば放電し、乾いていれば濡らす」武器です。MOD内で動きます。独立MODや毎tickの監視処理は追加していません。

Common Lispを丸ごと組み込んだものではありません。既存のS式パーサーを使い、武器向けの小さなLisp風言語（DSL）を作っています。この段階では変数定義・四則演算・ループはありません。

## 最初に試す

Minecraft 1.20.1 / Forge 47.4.0 / Java 17を対象としています。チートを使える検証用ワールドで、次の鉄の刀を取得します。

```mcfunction
/give @s the_four_primitives_and_weapons:iron_katana{maw_lisp_rune:1b}
```

乾いた場所にいる同じ敵を5秒以内に2回攻撃します。最初の命中で水滴が出て、次の命中で火花と音が出ます。通常の鉄の刀は対象外です。識別にはアイテムのNBTを使い、この段階では新しいアイコンや武器登録は増やしていません。

対象が水中や雨の中にいる場合も「濡れている」と判断します。武器が付けた濡れ状態は放電で消費しますが、水や雨の判定は残ります。濡れ状態は能力用の印で、バニラの水判定そのものを書き換えるものではありません。

`discharge 1.5` は、このMODのハンドラーが受け取った**防具計算後のダメージ**を1.5倍にします。別のダメージを追加したり、雷エンティティを召喚したりはしません。ほかのMODによる後続のイベント処理があれば最終結果は変わり得ます。

## 1. 式を読む

実際の定義は次のファイルです。

`src/main/resources/data/the_four_primitives_and_weapons/rune/on_hit.lisp`

```lisp
(on-hit
  (if (wet? target)
      (discharge 1.5)
      (soak 100)))
```

Lispでは、基本的に `(処理の名前 引数...)` と書きます。

- `(wet? target)`：対象が濡れているかを調べる条件。
- `(discharge 1.5)`：ダメージ倍率1.5の放電という効果。
- `(soak 100)`：100tick、つまり通常の20TPSでは5秒間、濡れた印を付ける効果。
- `(if 条件 真の場合 偽の場合)`：条件で効果を選ぶ。
- `(on-hit 式)`：この定義が命中時の処理であることを示す入り口。

「濡れているなら放電、そうでなければ濡らす」という日本語を、そのまま木の構造へ置き換えています。

## 2. 文字列から木を作る

担当：`src/main/java/the_four_primitives_and_weapons/ai/lisp/LispInterpreter.java`

既存パーサーの `parse` → `tokenize` → `readForm` の順に読みます。

例えば `(soak 100)` を読むときは、まず `(`、`soak`、`100`、`)` に分解します。次に `(` が来たらリストを作り、`)` まで中身を読みます。括弧の中に括弧があれば、同じ処理を再帰的に呼びます。

結果は概念的に `[Symbol("soak"), 100]` です。これが構文木（AST）の小さな枝になります。Javaの文字列 `"soak"` と命令名のシンボル `soak` は区別します。

**手書き練習**：紙に上の定義を書き、括弧の組ごとに囲んでください。`on-hit` の下に `if` があり、その下に条件・真の枝・偽の枝がある木を描ければ、パーサーが作る構造を追えています。

## 3. 木を実行できる処理へ変換する

担当：`src/main/java/the_four_primitives_and_weapons/rune/RuneScript.java`

ここが今回の技術的な中心です。既存インタプリターの `eval` で毎回ASTをたどる代わりに、読み込み時にJavaの小さな関数へ変換します。バイトコード生成やJITコンパイラーではなく、関数を組み立てる方式のコンパイルです。

```java
@FunctionalInterface
private interface Decision {
    Effect choose(boolean wet);
}
```

`Decision` は「濡れているかを受け取ると、効果を返すもの」です。式の入力と出力をこの型に固定します。

葉の `(soak 100)` は、濡れ状態に関係なく同じ効果を返せばよいので、次の形になります。

```java
Effect effect = new Effect(1, 100, false);
return wet -> effect;
```

`wet -> effect` はラムダ式です。普通のクラスで書くと、概念的には次と同じです。

```java
return new Decision() {
    @Override
    public Effect choose(boolean wet) {
        return effect;
    }
};
```

`Effect` は変更できないrecordです。葉ごとに読み込み時に作るため、命中ごとに同じ効果オブジェクトを新しく作る必要がありません。

`if` では先に両方の枝を変換してから、条件で片方を選ぶ関数を作ります。

```java
Decision whenWet = compileDecision(list.get(2));
Decision whenDry = compileDecision(list.get(3));
return wet -> wet ? whenWet.choose(true) : whenDry.choose(false);
```

`compileDecision` が自分自身を呼ぶので、`if` の中にもう一つ `if` を書くこともできます。**コンパイル時には両枝を検査し、命中時には選ばれた枝だけを実行する**点を区別してください。

**手書き練習**：まず `soak` だけを扱う処理を書き、次に `discharge`、最後に `if` を追加します。最初から全命令を一度に書かない方が、どこで木を読んでいるかを追いやすくなります。

## 4. 効果の選択とMinecraftへの反映を分ける

担当：`src/main/java/the_four_primitives_and_weapons/rune/RuneHitHandler.java`

命中イベントでは、サーバー側・プレイヤーの直接攻撃・識別NBT付きの鉄の刀、という条件を確認します。弓や反射ダメージで、手に持った剣の能力が誤発動することを避けます。

次に、水・雨・有効期限内の濡れ印から `wet` を求めます。

```java
RuneScript.Effect effect = RuneReloadListener.current().onHit(wet);
```

ここまでは「効果を選ぶ」処理です。その後、Javaがダメージ量の変更、濡れ印の保存、水滴・火花・音の生成を行います。濡れ印は対象エンティティの永続データへ期限とディメンションを保存します。毎tick減算するタイマーや、全敵を持ち続ける管理用Mapは不要です。

期限判定の考え方は `終了時刻 > 現在時刻` です。実世界の5秒ではなく、ゲーム内の100tickです。別ディメンションの印はこの判定に使いません。

追加ダメージのために `target.hurt(...)` を呼ぶと、ダメージイベントが再び発生する設計になりがちです。今回は受け取ったイベントの量を変えるため、この機能自身が再帰的に命中を発生させません。

## 5. 読み直しと失敗の扱い

担当：`src/main/java/the_four_primitives_and_weapons/rune/RuneReloadListener.java`

サーバーデータの読み込み時に、ファイルを読む→構文を検査する→判断関数へ変換する、の順で処理します。完成したものだけ `current` へ入れ替えます。構文エラーがあればログに理由を残し、直前の正常な定義を維持します。

文字列を読めるだけでは十分ではありません。未知の命令、引数の数、整数tick、倍率の範囲、括弧の対応も検査します。8KiB・深さ32・リスト128個の制限があり、この段階ではループや任意のJava関数呼び出しもありません。

定義を試すには、検証用ワールドの `datapacks/rune_lesson/` に次を置きます。

```text
rune_lesson/
  pack.mcmeta
  data/the_four_primitives_and_weapons/rune/on_hit.lisp
```

`pack.mcmeta`：

```json
{"pack":{"pack_format":15,"description":"Rune Lisp lesson"}}
```

`.lisp` ファイルには最初の式を書き、`/reload` します。ソースコード内のファイルを編集するだけでは、起動中のゲームが読むリソースは変わりません。

**手書き練習**：`100` を `40` にして濡れ印を2秒に、`1.5` を `2` にして倍率を2倍に変更します。次に `(soak 0)` を試し、読み込みを拒否して直前の定義が残るかを確認してください。

## テストと現在の範囲

```bash
bash sh/test/test-rune-lisp.sh
bash sh/test/test-luna-lisp.sh
./gradlew compileJava --offline --console=plain
```

純粋Javaのテストは、乾湿での分岐、入れ子、定義の独立性、連続したセンサー変更、数値の境界、不正構文を確認します。Minecraft内の粒子・攻撃・データパック切替は別途実機確認が必要です。

この段階では連鎖雷、GUI編集、サバイバル用の入手レシピは作っていません。まず1本の武器で「S式→AST→判断関数→効果→Minecraft」という経路を理解するための実装です。次に拡張するなら、`burn` など新しい葉を一つ足すと、各層の役割を確かめながら進められます。

Qiitaへ書く場合も、この経路を軸に、なぜ評価と副作用を分けたか、なぜ読み込み時に変換するか、失敗した定義をどう扱うかを、自分で試した結果と一緒に説明できます。
