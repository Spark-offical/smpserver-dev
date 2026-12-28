# 武器とアタッチメントを追加する

**1ファイルが1アイテムです。** [weapons](weapons) または [attachments](attachments) で近い性能のファイルをコピーし、ファイル名と中身を変更します。名前はゲーム内の表示用、拡張子を除いたファイル名は他の設定から参照するIDです。IDには英小文字で始まる英小文字・数字・ハイフン・アンダースコアを使います（最大32文字）。

## まず試す

[試作用の銃 VX-7](weapons/vx7.json.example) と [レアの V2 グリップ](attachments/v2.json.example) は初期状態では無効です。リポジトリ直下で以下を実行すると両方を追加できます。既に同じファイルがある場合は上書きしないでください。

```powershell
Copy-Item content/weapons/vx7.json.example content/weapons/vx7.json
Copy-Item content/attachments/v2.json.example content/attachments/v2.json
python tools/catalog.py
```

VX-7 は AKM の外見を使う24発のセミオートです。V2 は AKM と VX-7 専用で、反動を30%軽減します。V2 だけ試す場合は `weapons` を `["akm"]` に変更します。元に戻す場合は追加した2ファイルの拡張子を `.json` 以外にして再ビルドします。

## 武器

[akm.json](weapons/akm.json) をコピーする場合、最低限 **ファイル名・name・order** を変更します。2〜9丁まで登録でき、全て射撃場のホットバーに並びます。UI用に予約した `bag_`・`bench_`・`workbench` で始まるIDは使えません。

| 項目 | 設定 |
|---|---|
| name | 重複しない表示名。英大文字、数字、ハイフンで10文字以内 |
| order | 1〜9999の重複しない整数。小さい順にホットバーへ詰めて配置 |
| model | 下表の外見、アニメーション、取り付け位置を使用 |
| category | AR / SMG / SG / SR / LMG / HG。選択バーの分類と腰撃ちの照準 |
| mode | AUTO は長押しで連射。SEMI、PUMP、BOLT は単発。後ろの2つは作動音あり |
| capacity | 装弾数 1〜99 |
| delayTicks / reloadTicks | 次の発射までの間隔 1〜200、装填時間 1〜1200。通常20 tickで1秒 |
| damage / pellets | バトロワでの1弾あたりの基本ダメージ 1〜1000、1回で飛ぶ弾数 1〜32 |
| recoil | 反動の強さ 0〜10 |
| hipSpread / aimSpread | 腰撃ち時と照準時のばらつき 0〜1。小さいほど正確 |
| zoom / scope | 照準時の移動速度補正によるズーム 0〜0.99。scope が true ならスコープ、false ならドット |
| tone | 射撃音などのピッチ 0.5〜2 |
| starter | バトロワの初期装備。1丁だけ true にして weight は0にする |
| weight | バトロワの出現割合。下記参照 |

| model | 対応部位 |
|---|---|
| akm / mp5 / m249 | grip・laser・mag |
| m870 | laser |
| awp | mag |
| g17 | laser・mag |

## アタッチメント

[vertical.json](attachments/vertical.json) をコピーし、ファイル名と表示名を変えます。銃の設定は変更不要です。

| 項目 | 設定 |
|---|---|
| name | 一覧に出る固有の名前。10文字以内 |
| slot | grip は反動、laser は腰撃ちのばらつき、mag は装填時間に作用 |
| reduction | 軽減率を0〜99の整数で記入。20なら20%減 |
| weapons | `["*"]` は取り付けられる全銃に対応。限定するなら `["akm", "mp5"]` のように**武器のファイル名から拡張子を除いたID**を指定 |
| rarity | [rarities.json](rarities.json) のキー。追加する場合は表示名（6文字以内）と色（#RRGGBB）を登録 |
| weight | バトロワの出現割合。レアリティの色と出現割合は別々に設定 |
| mass | バッグに入れたときの1個分の重さ。1〜12の整数で、省略時は1 |

**バッグの上限は12**です。救急キットは1個で3、装着済みのパーツは0として数えます。たとえば重さ2のグリップを装着すると、バッグに2の空きができます。交換するときは新しいパーツを取り出した後に古いパーツが入るか判定します。容量が足りないときは装備も所持数も変わりません。

**出現割合**は0〜100の整数です。銃とパーツは別々に抽選します。同じ枠で10と2なら前者が5倍出やすく、0は地面に出ません。銃は最低1丁を正の値にします。全パーツを0にするとパーツ物資の枠は救急キットになります。射撃場では出現割合に関係なく試せます。

## 反映

1. UTF-8で保存し、`python tools/catalog.py` で設定を検査します。エラーには対象ファイルや項目が表示されます。
2. リポジトリ直下で `.\gradlew.bat build` を実行し、成功したら `python tools/check_pack.py` でJARとリソパの整合性を確認します。ビルド環境は[プロジェクトのREADME](../README.md)を参照してください。
3. この環境では通常の起動スクリプトが `build/libs/Kestrel.jar` をコピーします。サーバーを再起動し、新しいリソパで再接続してください。JSONを保存しただけでは稼働中のゲームには反映されません。

銃の外見と部位ごとのパーツ形状は既存のものを共用します。新しい立体形状には [shapes.py](../tools/shapes.py) や [workbench.py](../tools/workbench.py) のモデル制作が必要です。新しい取り付け部位や効果の追加にはゲーム側の実装も必要です。
