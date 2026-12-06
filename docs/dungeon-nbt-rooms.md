# NBTで部屋を作る：内装・形・将来の地形対応

対象はMinecraft 1.20.1 / Forgeです。部屋はストラクチャーブロックで保存したNBT、部屋一覧はJSON、部屋の選択と配置順の計算はLisp、実際の配置はJavaで担当します。

## まず見本を試す

正方形（9×6×9）と十字形（13×6×13）の見本を同梱しています。床の照明や柱もNBTに入っているので、後から内装を組み立てる必要はありません。見本は `bash sh/generate/generate-dungeon-templates.sh` で再生成できます。実装は `tools/dungeon/GenerateDungeonTemplates.java` にあり、Minecraft本体のNBT書き出し機能を使います。このコマンドは見本2ファイルを上書きするので、自作の部屋は別IDで保存してください。自分の建築はストラクチャーブロックで保存して置き換えられます。

```mcfunction
/lispdungeon nbt-preview 42 ~ ~5 ~
/lispdungeon place 42 ~ ~5 ~
```

権限レベル2が必要です。座標は**入口の部屋の床中央**。同じ位置に立って同じシード・座標を指定すると、プレビューしたNBT配置を生成します。`nbt-preview` はテンプレートを読んで座標を表示するだけで、空間検査や配置はしません。

`place` は部屋と廊下の全範囲が空気であること、高さとワールド境界内であること、チャンクが既に読み込まれていることを検査してから配置します。草・水・建築物があると中止します。検証用のクリエイティブワールドで、空中など十分に空いた場所を使ってください。床の支持はまだ作らないので、空中指定なら浮いたダンジョンになります。

部屋は最大64、テンプレートは最大32種類、部屋と廊下の外接箱の合計は32,768セルまでです。配置は現在コマンド実行中にまとめて行うため、大きな設計図では一時的にサーバーの処理時間が増えます。毎tickに分割する配置キューは今後の拡張です。

既存建築や地形を自動で削る処理はありません。ただし配置中にテンプレートや他MODの処理で失敗すると、配置済みの部分が残る場合があり、自動ロールバックもありません。

## 自分の部屋を保存する

```mcfunction
/give @s minecraft:structure_block
```

1. 部屋を建築する。範囲の最下段を床（ローカルY=0）にする。
2. ストラクチャーブロックを保存モードにし、範囲と名前を指定して保存する。部屋内の空気も含める。
3. 保存されたワールドの `generated/<namespace>/structures/<name>.nbt` を取り出す。
4. 自作データパックの `data/<namespace>/structures/<name>.nbt` に置く。
5. 部屋一覧JSONにIDを追加し、`/reload` する。

例えば `mybuild:rooms/library` なら、データパック側のファイルは `data/mybuild/structures/rooms/library.nbt` です。IDには `.nbt` を付けません。MODに同梱する場合は `src/main/resources/data/` 以下へ同じ配置で置けます。

Minecraft 1.20.1用の最小データパック構成：

```text
my_dungeon/
  pack.mcmeta
  data/
    mybuild/structures/rooms/library.nbt
    the_four_primitives_and_weapons/dungeon/rooms.json
```

`pack.mcmeta`：

```json
{"pack":{"pack_format":15,"description":"My dungeon rooms"}}
```

`rooms.json`：

```json
{
  "templates": [
    "mybuild:rooms/library",
    "the_four_primitives_and_weapons:dungeon/square",
    "the_four_primitives_and_weapons:dungeon/cross"
  ]
}
```

一覧は1〜32種類。順番がLispから見えるテンプレート番号になります。チェストなどのブロックエンティティはテンプレートの一部として配置されます。構造物内のエンティティは今回の配置では無視します。テンプレートの拡大縮小・回転は行いません。

## 出入口のルール

NBTには形と内装が入りますが、一般のNBTだけでは「どこを接続口として使うか」は決まりません。今回の小さな実装では次のルールを使います。

| 項目 | 今回のルール |
| --- | --- |
| X・Zのサイズ | 7・9・11・13のいずれか（奇数） |
| Yのサイズ | 5〜12ブロック |
| 部屋の中心間隔 | 16ブロック |
| 床 | ローカルY=0 |
| 入口 | 東西南北それぞれの辺の中央、幅3・高さ3 |
| 入口の空間 | ローカルY=1〜3が空気 |
| 廊下 | 内幅3・高さ3、石レンガの床・壁・天井 |

すべての入口から部屋の内部へ歩けるように建築してください。十字形・L字形・中庭など、外接サイズ内での形や内装は自由ですが、使われる入口までの道が必要です。現状は入口や内部通路のブロックを自動解析・検証しないため、サイズが正しいだけでは通行可能とは限りません。

`DungeonTemplatePlan` はNBTの実寸から部屋の外接箱と廊下の隙間を計算します。外接箱は中庭などの空気部分も含みます。将来、大きな部屋や好きな位置の入口を扱うなら、接続口を別データで定義するかJigsawブロックを使う方式へ拡張できます。

## Lispが決めるもの

```lisp
(rule room-template (rand-int 0 (- template-count 1)))
```

テンプレート数が3なら、0〜2を選びます。部屋を作るたびに式を評価するため、同じダンジョンで異なるNBTを組み合わせられます。

入口だけ最初のテンプレートに固定する例：

```lisp
(rule room-template
  (if (= room-index 0)
      0
      (rand-int 0 (- template-count 1))))
```

`layout.lisp` は `data/the_four_primitives_and_weapons/dungeon/layout.lisp` で上書きできます。

`preview` は従来の数値だけの設計図で、`room-width` と `room-depth` を使います。`nbt-preview` と `place` はNBTの実寸を使い、これらの寸法式は評価しません。NBTモードの再現には、シードに加えてLisp定義・一覧の順序・NBT内容・生成コードが同じであることが必要です。

## 手書きで追う順番

1. `DungeonLayoutScript.Shape`：なぜ実寸を受け取るのか。
2. `generate(seed, templates)`：Lispの番号から実寸を取り出す部分。
3. `DungeonTemplatePlan.create`：中心座標からNBTの最小座標へ変換する部分。
4. `DungeonTemplatePlacement.plan`：NBTとJSONを読む部分。
5. `DungeonTemplatePlacement.place`：事前検査と実際の配置を分ける部分。

例えば幅9の部屋の中心Xが100なら、NBTの最小Xは `100 - 9 / 2 = 96`、最大Xは104です。隣の部屋が中心X=116・幅13なら最小Xは110。間の廊下はX=105〜109になります。この計算を紙に描くと、内装を変形させずにつなぐ意味が分かります。

## あとで地形へ合わせるには

設計図を作る `DungeonTemplatePlan` はMinecraftの地形を読みません。地形から配置先を決める処理を前段に置ける構造です。今のコマンドは同じ床高さで配置するだけで、自然生成にはまだ登録していません。

地上の建築物を扱う段階では、まず建物の足元の高さを複数点調べます。代表の高さと最大高低差を求め、急斜面・水上・崖を候補から除外するか、基礎や柱で支えるかを決めます。NBT本体を地形の各列に合わせて上下へ伸縮させると建築が崩れるので、建物の形は保ち、周囲と基礎を調整する方針です。

ダンジョンで部屋ごとに高さを変える場合は、廊下にも階段や坂の部品が必要です。床高さだけを個別に地面へ合わせると入口がつながらなくなります。自然生成では生成中チャンクの範囲や構造物登録も扱うため、今回の手動配置コマンドとは別の接続処理として作ります。

## 検証

```bash
bash sh/test/test-dungeon-lisp.sh
bash sh/test/test-dungeon-nbt.sh
```

前者はシード・接続・テンプレートの実寸・四方向の廊下計算を確認します。後者はMinecraft本体のNBTデコーダーで見本を読み、サイズ・4つの出入口・内装を確認します。実ワールドでの歩行、他MOD併用、自然生成や地形対応は別の実機検証が必要です。

## 地形に合わせる登録・配置

独立した建物や像については、[建造物登録とLisp地形処理](surface-building-registration.md)を追加しました。JSON1個での登録、足元の高さの数式、基礎付き配置、自然生成を扱います。部屋同士をつなぐダンジョンの床を個別に上下させる処理は、廊下の階段対応が必要なため別です。
