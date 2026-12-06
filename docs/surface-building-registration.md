# 建造物を簡単に登録し、Lispの数式で地形に合わせる

対象はMinecraft 1.20.1 / Forgeです。像・小さな祠・建物などをストラクチャーNBTで作り、JSONを1個置いて登録します。部屋一覧への追記や、建造物ごとのJavaクラス・レジストリ登録は不要です。

## 最小の登録

自作NBTを `example:statue` という名前で保存した場合、データパックは次の構成です。

```text
my_buildings/
  pack.mcmeta
  data/example/
    structures/statue.nbt
    surface_buildings/statue.json
```

`pack.mcmeta`：

```json
{"pack":{"pack_format":15,"description":"My buildings"}}
```

`surface_buildings/statue.json`：

```json
{"natural": true}
```

NBTとJSONを同じ名前にすると、建造物IDもNBTのIDも `example:statue` になります。サブフォルダーも使えます。コマンドだけで試すなら `{}` で登録でき、自然生成は無効になります。

ストラクチャーブロックの保存先はワールドの `generated/example/structures/statue.nbt`。このファイルをデータパック側へコピーします。NBT範囲の一番下を床・台座（ローカルY=0）にしてください。空の余白を下に入れると、その余白の分だけ浮いた見た目になります。

`/reload` 後に確認します。

```mcfunction
/surfacebuilding list
/surfacebuilding preview example:statue
/surfacebuilding place example:statue
```

権限レベル2が必要です。現在位置のX/Zを建造物の中央に使い、YはLispが計算します。座標を明示する場合は末尾に `100 0 200` のように指定できますが、Yは使いません。`preview` はNBT原点・Lispの結果・配置可能かを表示し、ブロックは変更しません。`place` は同じ地形検査の後にNBTと基礎を置きます。

同じ短縮名が一つだけなら、`example:statue` は `statue` と省略できます。同名が複数の名前空間にある場合は完全なIDを指定してください。明示した `minecraft:statue` などの名前空間は別の名前空間へ読み替えません。`list` のIDをクリックすると確認コマンド、`[配置]` をクリックすると配置コマンドが入力欄に入るので、内容を確認して実行できます。

同梱の登録例は `/surfacebuilding preview the_four_primitives_and_weapons:example` で試せます。これは既存の正方形の見本NBTを参照し、自然生成は無効です。

配置できない場合、見本ならまず木や水のない9×9以上の場所で確認してください。足元の検査で止まった場合は、問題の座標・ブロックID・理由を表示します。`地形判定: 不適合` はLispの `fits` がfalseを返した状態で、既定では高低差4ブロックまでを許可します。判定が不適合なら、表示された土台の個数は予定数で、まだ配置していません。障害物のエラーには、その位置とブロックIDを表示します。

## 違う名前のNBTや専用の数式を使う

```json
{
  "template": "example:sculptures/guardian",
  "rules": "example:terrain/guardian.lisp",
  "dimension": "minecraft:overworld",
  "natural": true
}
```

- `template`：省略するとJSONと同じIDのNBT。
- `rules`：省略すると本MODの `terrain/default.lisp`。
- `dimension`：省略するとオーバーワールド。
- `natural`：省略するとfalse。trueで自然生成の抽選候補。

上の数式ファイルは `data/example/terrain/guardian.lisp` です。拡張子 `.lisp` も指定します。JSONの場所・名前が登録IDで、`template` はその登録が参照する建築素材です。

登録JSONは全名前空間の `surface_buildings/` 以下から自動発見します。同じIDはデータパックの通常の優先順位で上書きできます。最大128件。JSONと数式は各8KiBまでです。未知のキーや不正な数式があると、ログに理由を出し、直前の正常な登録一覧を維持します。削除した登録は、正常な再読み込みが完了すると一覧から消えます。

## 地形の数理処理はLispに書く

既定の式：`data/the_four_primitives_and_weapons/terrain/default.lisp`

```lisp
(define ordered (sort heights))
(define count (length ordered))
(define low (nth 0 ordered))
(define high (nth (- count 1) ordered))
(define spread (- high low))

(rule fits (<= spread 4))
(rule floor-y high)
(rule spawn (< roll 0.02))
(rule foundation-depth (max 0 (- floor-y ground-y)))
```

Javaは足元の全列を調べ、最初の空気ブロックのYを `heights` というリストで渡します。最低値・最高値・高低差・床の採用位置・生成確率の式はLispで評価します。`sort` などの基本的なリスト操作はJavaからLisp関数として公開しています。完全なCommon Lispではなく、既存評価器を使った小さなDSLです。

例：`heights = (64 65 67)`。

1. `sort` で高さを小さい順に並べる。
2. `nth` は0から始まる位置の値を取り出す。最初は64、最後は67。
3. `spread` は `67 - 64 = 3`。
4. `fits` は `3 <= 4` なのでtrue。
5. `floor-y` は67。低い2列に3段・2段の基礎を入れ、高い列はそのまま支えにする。

建築の形を列ごとに上下へ伸縮させず、水平なNBTと基礎を地形へ合わせる方式です。Javaで固定した高低差を判定しているのではなく、`4` を `8` に変えるとLispの判定が変わります。ただし、実際の配置には次節の範囲検査も適用します。

各列の土台の深さも `foundation-depth` で計算します。`floor-y` は決定した床高さ、`ground-y` はその列の地面の直上Yです。

| 地形の高さ一覧 | 床の高さ | 追加する土台の深さ |
| --- | --- | --- |
| 64・64・64（平地） | 64 | 0・0・0 |
| 64・65・67（斜面） | 67 | 3・2・0 |

つまり平地にはNBTに含めた台座・床だけを置き、追加の土台を下へ掘り込みません。斜面も地面そのものを置き換えず、低い列と床の隙間だけを埋めます。`max 0` は深さを負にしないための式です。配置側でも、算出深さが地面との隙間と一致することを検査し、余分な地下埋め立てや浮いた土台を拒否します。`preview` の `foundation-blocks` には追加する土台の合計数が出るので、平地なら0になることを確認できます。

`foundation-depth` は省略可能で、省略時も同じ式を使います。この式内では `floor-y` と `ground-y` を参照できます。建物全体の観測を使う `fits` や `floor-y` とは分けて、各列の隙間を計算します。

使える入力：

| 名前 | 値 |
| --- | --- |
| `heights` | NBTの外接範囲の足元の高さ一覧 |
| `width` / `depth` | NBTの実際のX/Zサイズ |
| `roll` | 自然生成の抽選値。0以上1未満 |

`define` は上から順に評価します。リスト操作は `sort`・`length`・`nth`・`sum`、数値操作は四則演算・比較・`min`・`max`・`floor`・`ceil`、条件は `if`・`and`・`or`・`not` を使えます。ループや自分で定義する再帰関数は公開していません。定義は最大16個、括弧の深さ32、リスト形式128個までです。

中央値を手計算・実装してみる例（奇数個の場合）：

```lisp
(define median (nth (floor (/ count 2)) ordered))
```

中央値や平均を使って傾斜の評価を変えることもできます。なお、床を最高点より下げると掘削が必要になるため、現在の配置処理では拒否します。ルールの結果の型は `fits` と `spawn` が真偽値、`floor-y` が整数です。

## 配置時の範囲検査

- NBTのX/Zは各1〜15、Yは1〜48、外接体積は16,384セルまで。
- 足元が水・空洞・支持できない地面の場合は中止。
- 基礎は外接範囲全体の低い列を石レンガで埋める。深さは最大8段。
- 床が足元より低い場合は中止。崖を削ったり既存建築を撤去したりしない。
- 建築本体と基礎の範囲に、置換不能なブロック・ブロックエンティティ・液体があれば中止。空気や置換可能な草などは使用できる。
- ワールドの高さ制限と境界内で、必要なチャンクが既に読み込まれている必要がある。
- NBTのエンティティは無視。回転やミラーはまだ行わない。

これらはLispが極端な値を返した場合にも適用します。大きな建築、整地・切土、水上、橋脚だけの基礎、回転は現在の対応範囲外です。配置に失敗すると一部が残る可能性があり、自動ロールバックはありません。

## 自然生成の仕組み

共通Featureを一つだけ登録し、オーバーワールド系バイオームへ `surface_structures` 段階で追加しています。建造物を増やすたびにworldgen用JSONを増やす必要はありません。

まず8分の1の頻度で候補チャンクの処理へ進みます。現在のディメンションで `natural: true` の登録から一つを均等に選び、チャンク中央の地形を調べます。Lispの `spawn` と `fits` がtrueで、配置時検査も成功した場合だけ生成します。

既定の `spawn` は2%なので、地形がすべて適合した場合でもおおむね400チャンクに1回の頻度です。実際には候補選択と地形不適合が加わります。個々の登録ごとに2%ずつ生成する仕組みではありません。

自然生成の書き込みは生成中のチャンク内に収め、隣のチャンクを追加生成しません。現在の15ブロック以内というサイズ制限は、この境界を明確にするためです。自然生成は**これから生成されるチャンク**に適用され、既存チャンクには後から追加しません。登録の変更は `/reload` できますが、MOD自体を初めて導入する際のレジストリ追加にはゲームの再起動が必要です。

同じワールドシードでも、登録・Lisp・NBT・MOD構成を変えれば、これから作るチャンクの結果が変わり得ます。手動の `place` は生成確率を無視して地形適合だけを検査します。

共通Featureを追加する標準のバイオーム指定は `#minecraft:is_overworld`。別ディメンションの自然生成へ対応するには、そのディメンションで使うバイオームにもFeatureを追加するデータ設定が必要です。

## 手書きで理解する順番

1. 高さ `64・65・67` から最低・最高・高低差を紙に書く。
2. `default.lisp` の `spread` と `fits` を書き、許容差4を2へ変えた結果を予想する。
3. `TerrainRules.evaluate` で生の高さリストがLispへ渡るところを読む。
4. `SurfaceBuildings.prepare` でJSONから登録IDを作るところを読む。
5. `SurfacePlacement.plan` → `validate` → `place` の順に読む。観測・判断・書き込みが別になっていることを確認する。
6. 自分のNBTを登録し、まず `preview` で高さを確認してから検証用ワールドで置く。

```bash
bash sh/test/test-surface-lisp.sh
bash sh/test/test-surface-registration.sh
bash sh/test/test-dungeon-lisp.sh
./gradlew compileJava --offline --console=plain
```

地形数式は平地・斜面・崖、1000種類の高さ一覧、入力境界、不正な数式で検証します。登録テストはMinecraft本体のデータパック読み込みを使い、複数の名前空間、IDの省略、Lisp参照、不正設定時の復帰、登録削除を確認します。実ワールドの像・基礎・自然生成や他MODとの併用を確認したものではありません。
