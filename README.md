# 智能快递柜 · 控制台项目

> 招新考核最终项目 · 纯 JDK 标准库实现（无第三方依赖）
> Java 21 ／ 控制台 ／ 文件持久化 ／ 147 条自动化自测全部通过

一个模拟小区快递柜的 console 程序：100 个柜体、存件、取件、个人记录查询、管理员柜体管理，
数据落在程序根目录的 `locker_data.txt` 里，重启自动恢复。

---

## 一、运行环境

| 项目 | 要求 |
|---|---|
| 操作系统 | Windows 10 / 11（中文控制台，GBK/CP936） |
| JDK | 17 及以上，**实测 JDK 21.0.12**（`javac 21.0.12`） |
| 第三方依赖 | 无，只用 JDK 标准库 |
| 源码编码 | UTF-8（编译必须带 `-encoding UTF-8`） |
| 数据文件编码 | UTF-8（VS Code 可直接打开，不会乱码） |

`java` / `javac` 需在 PATH 中：

```bat
java -version
javac -version
```

---

## 二、目录结构

```
李贺森-2026081036-最终项目-智能快递柜/
├── 提交说明.md                   提交封面：材料清单、快速开始、演示建议
├── build.bat                     编译脚本（纯 ASCII，双击即用）
├── run.bat                       启动控制台程序
├── run-test.bat                  编译并运行自动化自测
├── README.md                     本文件
├── 实现大纲.md                    需求拆解 / 架构 / 类设计 / 验收 / 面试问答
├── 运行结果.txt                   编译 + 自测 + 三段交互演示的真实输出（UTF-8）
├── locker_data.txt               数据文件（UTF-8；首次存件后自动生成，不随提交附带）
├── src/
│   └── locker/
│       ├── app/
│       │   ├── ConsoleApp.java    主程序：菜单、交互、表格展示、管理员
│       │   └── ConsoleIO.java     控制台输入输出 + GBK/UTF-8 编码处理
│       ├── model/
│       │   ├── Locker.java        柜体模型（编号/规格/占用/手机号/取件码/时间戳）
│       │   ├── LockerSize.java    规格枚举（大柜 1-30、中柜 31-70、小柜 71-100）
│       │   └── StorageRecord.java 存件记录快照（落盘单位）
│       ├── service/
│       │   ├── LockerManager.java 业务核心：初始化、存件、取件、查询、落盘编排
│       │   ├── PickupCodeGenerator.java  取件码生成（6 位，数字+大写字母）
│       │   ├── LockoutTracker.java       错误计数与锁定（可注入时间源）
│       │   ├── StoreOutcome.java         存件结果（成功/失败原因枚举）
│       │   └── PickupOutcome.java        取件结果（含剩余次数/剩余秒数）
│       ├── storage/
│       │   ├── LockerRepository.java     读写 locker_data.txt、原子写、损坏备份
│       │   └── DataFileException.java    受检异常：文件读写/格式错误
│       └── util/
│           ├── Validators.java   手机号、取件码、数字输入校验与规范化
│           ├── TextTable.java    控制台表格（按中文显示宽度对齐）
│           └── TimeFormats.java  时间戳 → yyyy-MM-dd HH:mm:ss
├── test/
│   └── LockerSelfTest.java       自动化自测（自带 main，不用 JUnit）
└── out/                          编译产物（build.bat 生成）
```

---

## 三、启动步骤

### 3.1 标准流程（推荐）

1. 双击 **`build.bat`** → 清理并编译，成功时输出 `[OK] Compilation finished.`
2. 双击 **`run.bat`** → 进入控制台主界面
3. 双击 **`run-test.bat`** → 编译并运行自测，最后一行 `[OK] All self test checks passed.`

> 三个 bat 的内容全部是纯 ASCII 英文，避免 cmd 解析 UTF-8 注释时出现乱码或「'rem' 不是内部命令」之类的问题。

### 3.2 命令行手动执行

```bat
cd /d "%~dp0"
javac -encoding UTF-8 -d out -sourcepath src src\locker\app\ConsoleApp.java
java -cp out locker.app.ConsoleApp

rem 自测
javac -encoding UTF-8 -cp out -d out test\LockerSelfTest.java
java -cp out locker.test.LockerSelfTest
```

> `build.bat` 里改成了显式列出 15 个源文件（而不是 `dir /s /b > _sources.txt` 的 argfile 方案）：
> argfile 由 cmd 按本地代码页写出，而 JDK 18+ 的 javac 可能按 UTF-8 读取，
> 一旦工程放在中文目录下就会报 `file not found`。显式文件名都是 ASCII，没有这个风险。

### 3.3 回到「全部空闲」的初始状态

删除程序根目录的 `locker_data.txt` 即可（下次启动会显示「暂无历史文件，使用初始状态」）。

---

## 四、功能清单对照

### 4.1 柜体与初始化

| 任务书要求 | 实现情况 | 入口 |
|---|---|---|
| 固定 100 个柜体，编号 1—100 | 启动时按 1—100 建柜，`List<Locker>` 下标 0 对应 1 号柜 | `LockerManager#buildEmptyLockers` |
| 大柜 30、中柜 40、小柜 30 | 规格写在枚举区间里，见第五节分配方案 | `LockerSize` |
| 启动时全部初始化为空闲，再读历史恢复占用 | `initialize()`：先重建 100 个空闲柜，再逐条回填 | `LockerManager#initialize` |
| 无历史文件 → 使用初始状态 | `Files.exists == false` 时 `load()` 返回空列表，不报错 | `LockerRepository#load` |
| 文件损坏/格式错 → 提示异常、启用全新初始状态、不崩溃 | 捕获 `DataFileException` → 记录启动提示 → 备份为 `.corrupt` → 重建空闲柜 → 写回空文件 | `LockerManager#initialize` |

### 4.2 普通用户：存件

| 任务书要求 | 实现情况 |
|---|---|
| 校验 11 位纯数字手机号 | 正则 `[0-9]{11}`，`\d` 会放过全角数字因此不用 | `Validators#isValidPhone` |
| 用户选择大/中/小包裹尺寸 | 菜单 1/2/3，也接受「大/中/小/大柜…」，非法输入提示重来 | `ConsoleApp#handleStore`、`LockerSize#parse` |
| 按柜号顺序分配对应规格首个空闲柜 | 从 1 号开始顺序扫描，取第一个同规格且空闲的柜体 | `LockerManager#findFirstFreeLocker` |
| 生成 6 位数字+大写字母混合随机取件码 | 固定 1 位数字 + 1 位字母各占一位，其余 4 位随机，再洗牌 | `PickupCodeGenerator#randomCandidate` |
| 关联手机号、取件码、存件时间戳，标记占用 | `Locker#occupy(phone, code, storedAt)` | `Locker#occupy` |
| 展示取件码 | 成功后打印柜号、取件码、手机号、存件时间 | `ConsoleApp#handleStore` |
| 对应规格已满 → 提示更换尺寸或稍后重试，返回主菜单 | `SIZE_FULL`：「大柜已全部占用，请更换包裹尺寸或稍后重试」 | `LockerManager#store` |

### 4.3 普通用户：取件

| 任务书要求 | 实现情况 |
|---|---|
| 输入取件码，按完整取件码匹配 | `[A-Z0-9]{6}` 完整正则 + `HashMap` 精确查找，5 位/7 位一律不匹配 | `Validators#isValidPickupCode` |
| 大小写不敏感 | 输入先 `strip() + toUpperCase()` 再查表，`ab12cd` 与 `AB12CD` 等价 | `Validators#normalizePickupCode` |
| 成功 → 释放柜体、清除记录 | `release()` + 移出索引 + 立即落盘 | `LockerManager#pickup` |
| 失败 → 提示并累计该手机号错误次数 | 错误计数按手机号维护；提示「第 N 次输错，还可尝试 M 次」 | `LockoutTracker#recordFailure` |
| 累计 3 次锁定 10 秒 | 阈值与时长是常量，测试用 1000ms 注入验证 | `LockerManager.DEFAULT_MAX_PICKUP_FAILURES` / `DEFAULT_LOCK_DURATION_MILLIS` |
| 锁定期间拦截该手机号所有用户操作并提示剩余时间 | 存件/取件/查询三个入口都先查 `lockRemainingMillis`，提示「剩余 N 秒」 | `ConsoleApp#printLockedNotice` |
| 超时自动解锁 | 惰性判定：查询剩余时间时发现已到期就清除计数与锁定 | `LockoutTracker#lockRemainingMillis` |
| 取件前先获取当前手机号，错误计数归属该手机号 | 交互顺序固定为「手机号 → 取件码」；锁定只影响该号，其他号与管理员不受影响 | `ConsoleApp#handlePickup` |

### 4.4 普通用户：个人查询

| 任务书要求 | 实现情况 |
|---|---|
| 输入本人手机号，展示全部未取件记录的柜号/取件码/存件时间 | 表格展示柜号、规格、取件码、存件时间（规格是附带的便利列） | `LockerManager#findRecordsByPhone` |
| 无记录时明确提示 | 「手机号 xxx 当前没有未取件的存件记录。」 | `ConsoleApp#handleMyRecords` |
| 锁定期间拦截 | 与取件同一套锁定判定 | 同上 |

### 4.5 管理员

| 任务书要求 | 实现情况 |
|---|---|
| 预设密码 `admin123` 进入管理模式 | 密码错误直接回主菜单，不给任何柜体信息 | `ConsoleApp#handleAdmin` |
| 管理权限与普通用户隔离 | 管理员只有「看柜体 / 查存件时间」两项，不能替用户存件取件 | 同上 |
| 规整表格展示全部柜号/规格/状态/手机号/取件码/存件时间 | 100 行 ASCII 边框表格，中文按 2 列宽对齐 | `ConsoleApp#printAllLockers`、`TextTable` |
| 空闲柜体的关联信息展示为 `--` | 手机号、取件码、存件时间三列都填 `--` | `TimeFormats.EMPTY` |
| 按指定柜号查询存件时间，精确到秒 | 输出 `yyyy-MM-dd HH:mm:ss`，并附手机号与取件码 | `ConsoleApp#queryLockerById` |
| 空闲柜体或无效柜号明确提示 | 「2 号柜（大柜）当前为空闲，没有存件时间。」／「无效柜号：柜号范围是 1-100。」 | 同上 |

---

## 五、柜体规格分配方案

采用任务建议的方案，并把区间写进枚举，避免魔法数字散落：

| 柜号区间 | 规格 | 数量 |
|---|---|---|
| 1 — 30 | 大柜 | 30 |
| 31 — 70 | 中柜 | 40 |
| 71 — 100 | 小柜 | 30 |
| 合计 | — | 100 |

**为什么把区间放进枚举**：建柜（`LockerManager#buildEmptyLockers`）、校验柜号（`findLocker`）、
恢复历史数据（`applyRecords`）三处都要判断「这个柜号是什么规格」。
如果三处各写一遍 `if (id <= 30) ...`，改区间时必然漏改一处；现在只有 `LockerSize` 一处真相。

---

## 六、数据文件格式

**位置**：程序根目录（运行时工作目录）下的 `locker_data.txt`
**编码**：UTF-8（无 BOM，LF/CRLF 均可读）
**每行一条记录，四段逗号分隔**：

```
柜号,手机号,取件码,存件时间戳（毫秒）
```

真实示例（本仓库附带的演示数据）：

```
31,13900002222,C4HMJR,1796038900376
32,13900002222,U1XW7H,1796038916497
71,13800001111,1XJJ8M,1796038900375
```

| 字段 | 类型 | 校验规则 |
|---|---|---|
| 柜号 | int | 1—100，且不能重复出现 |
| 手机号 | String | 11 位 ASCII 数字 |
| 取件码 | String | 6 位大写字母/数字，且不能重复出现 |
| 时间戳 | long | 正整数（毫秒，`System.currentTimeMillis()`） |

**写入策略**：

1. 每次成功存件 / 取件都**立即全量重写**（最多 100 行，成本可忽略）；
2. 先写 `locker_data.txt.tmp`，再用 `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)` 原子替换，
   拒绝「写到一半断电 → 文件半截」；
3. 写失败时**回滚内存状态**（存件撤销占用、取件恢复记录），保证内存与文件一致。

**损坏处理**：

- 字段数不对、柜号越界、手机号/取件码格式非法、时间戳非法、柜号或取件码重复、非 UTF-8 字节
  → 一律抛 `DataFileException`（带行号）；
- 上层捕获后：备份为 `locker_data.txt.corrupt` → 100 个柜体回到空闲 → 写回空文件 → 界面打印警告；
- **程序不崩**，用户可以直接继续存件。

---

## 七、取件码规则

| 规则 | 实现 |
|---|---|
| 6 位 | 长度常量 `PickupCodeGenerator.CODE_LENGTH = 6` |
| 数字 + 大写字母混合 | 构造时固定放 1 位数字、1 位字母，**保证**两者都出现（不是生成完再抽查） |
| 随机 | `Random`（可注入种子复现），生成后 Fisher–Yates 洗牌 |
| 不与现有有效记录重复 | 生成时传入「当前所有取件码（大写）」集合做查重，撞了就重抽 |
| 大小写不敏感 | 输入与存储都规范化成大写后比较 |
| 不接受部分码 | 必须是完整 6 位，5 位输入按「格式不符」直接判失败并计入错误次数 |

字符空间 36^6 ≈ 21.7 亿；同时在用记录最多 100 条，随机撞车概率极低，
仍保留 5000 次重抽上限（真耗尽则返回「取件码生成失败，请稍后重试」，不崩）。

---

## 八、错误计数与锁定规则

```
手机号 A 连续输错 3 次
   → 第 3 次的结果直接是「锁定」而不是「还差 2 次」
   → 锁定 10 秒（可注入，测试用 1000ms）
   → 期间 A 的存件 / 取件 / 查询全部被拦截，提示「剩余 N 秒」
   → 到点后自动解锁，且错误次数清零（不会「一错就再锁 10 秒」）
   → 取件成功也会清零错误次数
```

- **归属**：错误次数按**手机号**记，A 被锁不影响 B，也不影响管理员入口。
- **不持久化**：锁定状态只在内存里，重启即清零（任务书未要求持久化锁定状态，见「已知限制」）。
- **不重复累加**：锁定期间的操作直接拦截，不计入错误次数，也不刷新剩余时间。

---

## 九、设计说明

### 9.1 分层

```
app（ConsoleIO / ConsoleApp）        读输入、印结果，不含业务判断
        ↓ 调用
service（LockerManager 等）          业务规则：分配、生成码、锁定、回滚编排
        ↓ 依赖
model（Locker / LockerSize / Record）纯数据与自身一致性校验
        ↓ 依赖
storage（LockerRepository）          读写文件、格式校验、原子写、损坏备份
util（Validators / TextTable / TimeFormats）  无状态工具
```

依赖方向单向：`app → service → model / storage`，`storage` 不反向依赖 `service`，
所以换个界面（GUI）或换存储（数据库）都只动一层。

### 9.2 关键取舍

1. **结果对象代替异常**：柜满是业务常态，不是程序出错。`StoreOutcome` / `PickupOutcome`
   带「失败原因枚举 + 提示文案 + 剩余次数/秒数」，界面层 switch 一次就够，也不会把业务失败显示成崩溃。
2. **受检异常只用于「数据文件不可信」**：`DataFileException` 强制上层表态（回退 or 提示），
   而「手机号打错」不抛异常。
3. **时间源注入**：`LockoutTracker` 的时钟是 `LongSupplier`，测试里换成可推进的假时钟，
   「3 次锁定 / 超时解锁」毫秒级跑完，不必真的 sleep 10 秒；生产代码仍用 `System::currentTimeMillis`。
4. **落盘失败要回滚**：避免出现「界面显示已占用、重启后消失」的幽灵记录。
5. **中文表格按显示宽度对齐**：`TextTable` 用「宽度 2 的 CJK 区间」判断字符占几列，
   再用 ASCII 的 `+ - |` 画边框（GBK 控制台下也不会出现方块乱码）。

### 9.3 控制台编码处理（本项目最容易踩的坑）

Windows 中文控制台是 GBK(CP936)，而 JDK 18+ 的 `Charset.defaultCharset()` 固定为 UTF-8。
如果用默认字符集去读键盘，输入的中文就会乱码。所以 `ConsoleIO` 的解析顺序是：

```
1) System.getProperty("stdin.encoding")   // JDK 18+ 写入的控制台实际输入编码
2) System.getProperty("native.encoding")  // 本机编码（Windows 中文为 GBK）
3) Charset.defaultCharset()               // 最后兜底
```

> 实测：`java -XshowSettings:properties -version` 在本机输出
> `file.encoding = UTF-8`、`native.encoding = GBK`、`stdout.encoding = GBK`。
> 而 `stdin.encoding` 在「stdin 是管道/非控制台」的情况下并不存在，
> 若直接回落到 `defaultCharset()`（UTF-8）就会用错编码，所以加了第 2 级 `native.encoding` 兜底。

输出则**直接交给 `System.out`**：JVM 已按控制台编码转换（`stdout.encoding = GBK`），
自己再包一层 PrintWriter 反而容易二次转码出乱码。

### 9.4 演示录制的小机关

`ConsoleIO` 里有个 `LOCKER_ECHO_STDIN=true` 开关（环境变量）：
把交互过程重定向到文件时，终端的「按键回显」没有了，打开它程序会把读到的每一行输入补印出来，
`运行结果.txt` 里才能看清「用户到底输入了什么」。正常使用不设置该变量，行为与普通控制台程序一致。

---

## 十、已知限制

1. **单进程单终端**：没有 socket/多窗口，同一份数据文件不支持两个进程同时写。
2. **手机号不做真实性验证**：只校验 11 位纯数字，不校验首位是否为 1、不发验证码。
   （任务书只要求「11 位纯数字」；要收紧改 `Validators.PHONE_PATTERN` 一行即可。）
3. **取件时不校验手机号归属**：取件码本身就是凭证（6 位全局唯一），手机号只用于错误计数与锁定归属。
   若要求「必须本人手机号才能取」，在 `LockerManager#pickup` 里加一行
   `if (!phone.equals(target.getPhone())) return 取件码不匹配` 即可（会影响「代人取件」场景，故未默认启用）。
4. **锁定状态不落盘**：重启后清零。任务书未要求持久化；如需持久化，可在 `locker_data.txt` 之外加一个状态文件。
5. **数据文件损坏时整体回退**：不做「跳过坏行、保留好行」的部分恢复（避免把脏数据当真），
   而是整份备份为 `.corrupt` 后回到初始状态。
6. **管理员密码硬编码为 `admin123`**：演示用，真实项目应从配置或环境变量读。
7. **表格宽度按 CJK 区间估算**：emoji、组合字符会被算成 1 列，在极端情况下表格会错位。
8. **管理员全表一次列 100 行**：不做分页（题目要求「展示全部」）。

---

## 十一、常见问题

**Q：`run.bat` 提示找不到 `out\locker\app\ConsoleApp.class`？**
先运行 `build.bat`。

**Q：控制台中文是乱码？**
本项目的输出交给 JVM 按 `stdout.encoding` 转换，标准 Windows 控制台（GBK）下正常。
如果手动用 `javac`/`java` 重定向到文件后再看，请用支持 UTF-8 的编辑器打开，或用
`java -Dstdout.encoding=UTF-8 ...` 显式指定输出编码。

**Q：`locker_data.txt` 出现乱码或打不开？**
文件固定 UTF-8 写入；如果手工编辑后出现非法 UTF-8，程序启动会提示损坏并把它备份成
`locker_data.txt.corrupt`。

**Q：仓库里带着的 `locker_data.txt` 是什么？**
就是 `运行结果.txt` 里那段演示留下的 3 条记录（31/32/71 号柜），用来证明「重启能恢复占用」。
删掉它就是干净的初始状态。

**Q：自测会不会动我的数据文件？**
不会。`LockerSelfTest` 全部使用系统临时目录（`Files.createTempDirectory`），
跑完还会清理，不碰程序根目录的 `locker_data.txt`。
