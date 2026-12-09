# 官方工具控件对齐规格（BMF 发布.Node / BPF 表格）

> 目标：把「官方是下拉框/参照弹框、我们却是纯文本输入」的字段改成同类控件，**所有选择弹框一律带搜索**。
> 本文是只读调研产物：未修改任何 Java 文件、未编译。唯一写入文件即本文。

## §0 调研来源与可信度

### 0.1 已实际反编译/读取的类和资源

工具：`unzip -Z1`（列 jar）、`unzip -p`（取资源）、`javap -p -c -classpath <jar>`（反汇编字节码）。
CFR 0.152 位于 `/e/softs/cfr-0.152.jar`，但其 `/e/softs/...jar!class` 单类语法不可用，而本任务只允许写入本文、不能落盘临时 class，故全程用 `javap -p -c` 直接对 jar 读取，证据为**字段签名 + 常量池 + 字节码片段**。

**UAP Studio NC65**（`E:/softs/UAP-STUDIO20151229132355`）：
- `MDE/plugins/com.yonyou.studio.ria.rad.uapde.ui_6.5.0.20140512.jar`
  - `com/yonyou/uapstudio/uapde/publishwizard/wizard/FuncAndMenuModelWizard.class`（标题「功能菜单模型信息」）
  - `com/yonyou/uapstudio/uapde/publishwizard/page/FuncAndMenuModelPage.class`（标题「功能菜单界面模型」）
  - `com/yonyou/uapstudio/uapde/publishwizard/constvalue/FuncAndMenuModelConst.class`
  - `com/yonyou/uapstudio/uapde/publishwizard/utils/FuncMenuInfoJudgeUtil.class`（必填校验）
  - `com/yonyou/uapstudio/uapde/publishwizard/page/messages_zh_CN.properties`
  - `OSGI-INF/l10n/bundle_zh_CN.properties` → `Bundle-Name = 发布向导`
- `MDE/plugins/com.yonyou.studio.ria.rad.wizard.core_6.5.0.420140617.jar`
  - `nc/pubapp/billpage/CommonBeanPage.class` 及 `$2/$5/$7/$8`
  - `nc/pubapp/pade/wizard/common/loader/{FunCodeTreeDialog,MenuItemTreeDialog}.class`
  - `nc/pubapp/billpage/messages_zh_CN.properties`、`nc/pubapp/pade/wizard/common/loader/messages_zh_CN.properties`
- `MDE/plugins/com.yonyou.studio.ria.ui.editor_6.5.0.0.jar`
  - `com/yonyou/uapstudio/editors/common/ui/{FuncSelectionDialog,AbstractTableFilterDialog}.class`、`model/FuncInfo.class`
  - `com/yonyou/uapstudio/editors/common/ui/messages_zh_CN.properties`
- 另扫描该安装下 **2679 个 jar** 的全部 `*.properties`（UTF-8 + `\uXXXX` 解码）：**未发现「重量端」字样**，也未发现名为「发布 重量端(NC6系列) 节点」的向导页。

**YonBuilder Premium**（`E:/softs/YonBuilder Premium_windows_2022.11.14/eclipse/dropins/Yonyou/plugins/com.yonyou.studio.mdp_2021.11.0.jar`）：
- `ncmdp/views/{OperationView,OperationCellModifer,ParamCellModifer,OperationCellProvider,ParamCellProvider,OperationPropertyProvider}.class`
- `ncmdp/views/opImpl/OpItfImplView.class`
- `ncmdp/common/{MDPConstants,ParamTypeEnum}.class`
- `ncmdp/ui/{TypeSelectCellEditor,TypeSelectDialog,TypeSeleComp,MyComboboxCellEditor,CanZhaoSelDialog}.class`
- `ncmdp/views/messages_zh_CN.properties`、`ncmdp/model/activity/messages_zh_CN.properties`、`ncmdp/views/opImpl/messages_zh_CN.properties`、`ncmdp/common/messages_zh_CN.properties`、`ncmdp/ui/messages_zh_CN.properties`

### 0.2 可信度标记

- **[A]** 反编译字节码直接得到（字段签名、控件类型、数组常量、调用的 dialog 类）。
- **[B]** 官方 `messages_zh_CN.properties` 直接得到的中文标签/校验文案。
- **[C]** 依据标签/字段语义做的对应推断，**需用户或截图确认**。

**重要未找到项（不得编造）**：
1. 未找到任何含「重量端」的官方界面文案；**没有**证据表明存在一个逐字叫「发布 重量端(NC6系列) 节点」的向导页。
2. 因此 §1 按**字段与中文标签高度吻合**的原则对齐到两个官方向导：[A/B] 的 `FuncAndMenuModelPage`（功能注册/菜单注册）与 [A/B] 的 `CommonBeanPage`（功能信息/菜单信息/单据类型/元数据）。若用户截图对应的是第三处界面，需补截图后重做映射。
3. `FuncAndMenuModelPage` 的「功能性质」具体选项数组虽在字节码里出现，但未找到对应的中文资源键名逐一绑定，映射标注为 **[C]**。

---

## §1 BMF 发布对话框：官方字段/弹框清单与改造映射

### 1.1 官方向导页面结构 [A/B]

| 官方 bundle / 向导 | 页面 | 页面标题 | 分组 |
|---|---|---|---|
| `com.yonyou.studio.ria.rad.uapde.ui` · `FuncAndMenuModelWizard` | `FuncAndMenuModelPage` | 「功能菜单界面模型」/「功能菜单界面模型信息」 | 功能注册（一般信息与按钮注册）、菜单注册 |
| `com.yonyou.studio.ria.rad.wizard.core` · billpage 向导 | `CommonBeanPage` | 「基本信息设置」 | 功能信息、菜单信息、单据类型信息、元数据信息、业务组件信息 |
| 同上 | `CommonScriptPage` | 「参数设置」 | 模板参数、是否发布资源 |
| 同上 | `MultiLanguagePage` / `CommonLanguagePage` | 「多语资源设置」 | 功能多语、菜单多语 |
| 同上 | `CommonShowResPages` | 「资源信息显示」 | 点击下一步后生成资源预览 |
| 同上 | `CommonResGeneResultPages` | 「资源生成情况」 | 生成进度与结果 |

### 1.2 官方字段、控件类型、必填与校验

证据 1（`javap -p CommonBeanPage`，[A]）：
```
private org.eclipse.swt.widgets.Text text_FuncCode;        // 功能编码
private org.eclipse.swt.widgets.Text text_FuncName;        // 功能名称
private org.eclipse.swt.widgets.Text text_ParFuncCode;     // 上级节点编码
private org.eclipse.swt.widgets.Text text_menuItemCode;    // 菜单编码
private org.eclipse.swt.widgets.Text text_menuItemName;    // 菜单名称
private org.eclipse.swt.widgets.Text text_BillType;        // 单据类型
private org.eclipse.swt.widgets.Text text_billTypeName;    // 单据类型名称
private org.eclipse.swt.widgets.Combo combo_orgType;       // 组织类型（ComboViewer）
private org.eclipse.swt.widgets.Combo combo_busicomp;      // 业务组件
private org.eclipse.swt.widgets.Combo combo_billdate;      // 单据日期字段
private org.eclipse.swt.widgets.Text text_fileName;        // bmf文件名（浏览…）
private org.eclipse.swt.widgets.Text text_metaDataName;    // 元数据实体（只读回写）
private com.yonyou.uapstudio.metadatahandle.dialog.MetaFileListDialog bfmListDialog;
```

证据 2（`javap -p FuncAndMenuModelPage`，[A]）：
```
private Text textFCode, textFName, textFClass, textFDesc, textFHelpFile, textFMeta;
private Combo comboFOrgType, comboFAttr, comboFType;
private Button btnFCheckEnable;                 // 是否启用（复选框）
private Text textMCode, textMName, textMDesc;    // 菜单编码/名称/描述
private Text text_parentfuncode;                // 上级节点编码（浏览…）
private Text text_paramName, text_paramvalue;   // 参数名称/参数值
private FunCodeTreeDialog funcodeTreeDialog;    // 上级功能参照
```

**字段清单（合并两页）**：

| 官方中文标签 [B] | 控件 [A] | 值来源 [A/B] | 必填 [B] | 校验 [B] |
|---|---|---|---|---|
| 功能编码 | Text（带浏览按钮，可由 Excel 规划填充） | 手工/Excel/FunCodeTreeDialog | 是 | 「功能编码不能为空！」；库中重复提示「数据库中功能编码已存在！」 |
| 功能名称 | Text | 手工/Excel | 是 | 「功能名称不能为空！」 |
| 上级节点编码 | Text + 浏览按钮 → `FunCodeTreeDialog` | 功能编码树/Excel | 是 | 「上级节点编码不存在！」 |
| 组织类型 | Combo（ComboViewer，DB 加载 `OrgTypeVO`） | `org_orgtype` 类字典 | 是 | 「组织类型不能为空！」 |
| 功能点类型 | Combo | 4 项固定常量（见下） | 是 | 「功能点类型不能为空！」 |
| 功能性质 | Combo | 3 项固定常量（见下，[C]） | 是 | 「功能性质不能为空！」 |
| 是否启用 | Checkbox | — | 否 | — |
| 功能类名 | Text | 手工 | 否 | — |
| 功能描述 / 帮助文件名 | Text | 手工 | 否 | — |
| 元数据实体 | Text + 浏览按钮 → `MetaFileListDialog(shell, ".bmf")` | 项目内 `.bmf` 文件 | 是 | 「元数据实体不能为空！」；解析 `.bmf` 回填实体信息 |
| 参数名称 / 参数值 | Text | 手工 | 参数值必填 | 「参数值不能为空！」 |
| 菜单编码 | Text + 浏览按钮 → `MenuItemTreeDialog` | 菜单树/Excel | 是 | 「菜单编码不能为空！」；重复提示「数据库中菜单编码已存在！」 |
| 菜单名称 | Text（随菜单编码参照回填） | 参照回填 | 是 | 「菜单名称不能为空！」 |
| 菜单描述 | Text | 手工 | 否 | — |
| 模块编码 / 模块名 | 由项目 Excel（产品模块/菜单/功能规划）读取，缺失时手工输入 [B] | Excel/手工 | 是 | 「页面信息与Excel表格信息不符，例如：上级节点编码等信息，请修正！」 |
| 业务组件 | Combo（`combo_busicomp`） | 项目元数据组件 | 是 | 「业务组件输入错误，请重新输入！」 |
| 单据类型 / 单据类型名称 | Text | 手工/参照 | 条件必填 | 「单据类型已经存在，是否继续？如果继续，则只生成前台代码。」 |
| 单据日期字段 | Combo（`combo_billdate`） | 枚举字段 | 条件必填 | 元数据中单据状态类型必须为枚举 |
| bmf文件名 | Text + 浏览 → `MetaFileListDialog(".bmf")` | 项目 `.bmf` | 是 | 「元数据信息未发布，请发布元数据信息！」 |

固定下拉项（按字节码出现顺序，[A]）：
- 功能点类型 / 功能性质共 7 个文案：`FuncAndMenuModelPage_25..31` = 可执行功能、轻量级功能、附属功能、业务类功能、管理类功能、系统类功能、管理+业务类功能。字节码显示先构造 3 项数组（`25,26,27`），再构造 4 项数组（`28,29,30,31`）；**推断**功能性质 = 前 3 项、功能点类型 = 后 4 项 **[C]**。
- 组织类型：运行时从 `OrgTypeVO` 列表加载，**不是硬编码常量** [A]。
- `MDPConstants.VISIBILITYS`（BPF 用，见 §2）另列。

### 1.3 官方参照弹框逐个清单（重点：哪些我们做成了纯文本）

| 字段 | 官方弹框类与标题 [A/B] | 数据源 | 搜索条件与交互 [A] | 列表列 | 单选/多选 | 回写字段 | **弹框形态（本次插件 UI 目标）** |
|---|---|---|---|---|---|---|---|
| 上级节点编码 | `nc.pubapp.pade.wizard.common.loader.FunCodeTreeDialog`；提示「请先输入，然后选择所需要的功能编码」 | 项目 Excel（产品模块/菜单/功能规划），亦有 `setWizardPageNeededInfo` 从 DB 取 | 顶部 `Text text_funcode` + `ListViewer listViewer`；输入编码后 `syncContent()` 过滤；有「组织」过滤维度（`FunCodeTreeDialog_4..9`） | 功能编码 + 组织（[A] 字段 `funcStrList`/`moduleFuncMap`） | 单选 | `WizardPageNeedInfoVO` 中的**功能编码**（+ 连带模块/菜单信息） | **Table + 顶部搜索框**（官方为 `ListViewer` + 搜索；用户要求插件 UI 改 Table，见 §1.3.1） |
| 应用注册（功能注册表层级浏览） | 用户点名的层级参照；与上级节点编码同源 `sm_funcregister` | `sm_funcregister`（功能注册表，`cfunid/funcode/fun_name`） | 顶部搜索框 + 树形展开/折叠；按编码/名称过滤并保留命中节点祖先路径 | 编码 / 名称 / 详情 | 单选 | 回写 `funcode`（编码），`cfunid` 可作详情 | **Tree + 顶部搜索框** |
| 菜单编码 / 菜单名称 | `MenuItemTreeDialog`；标题「功能编码选择」，分组「菜单树」 | Excel `MenuItemRegVO` + `menuCodeNameMap`；对应 `sm_menuitemreg`（菜单注册表） | `TreeViewer treeViewer` 树形展示菜单层次；按功能编码读取后展开 | 菜单树节点（编码+名称） | 单选 | 同时回填 `text_menuItemCode`（**编码**）与 `text_menuItemName`（**显示名**） | **Tree + 顶部搜索框**（官方即树，与用户要求一致，保留） |
| 元数据实体 / bmf文件名 | `com.yonyou.uapstudio.metadatahandle.dialog.MetaFileListDialog`；提示「选择你需要的配置文件:」 | 项目内 `.bmf` | 传入扩展名 `.bmf`，弹框内按文件名/路径列表 | 名称、路径（[B] `MetaFileListDialog_1/_2`） | 单选 | 文件名 → `text_fileName`，随后 `BeanXmlLoader` + `AssembleMetadataParaMap` 解析并回填 `text_metaDataName` 等 | **Table + 顶部搜索框**（此处列映射为 文件名 / 路径 / 位置） |
| 功能节点（通用参照） | `com.yonyou.uapstudio.editors.common.ui.FuncSelectionDialog`；标题「选择功能节点」；提示「输入功能节点编码或名称：」；列标题 [B]「功能编码」「功能名称」 | 传入 `List<FuncInfo>` 或 `IProject` 查询 | 顶部 `Text txt_search` + `TableViewer`，`ModifyListener` 实时触发 `doFilter(String)`；过滤规则 [A]：`funcCode.contains(s) || funcName.contains(s)`（**大小写敏感的子串包含**，空串显示全部）；无分页、无排序器 | 功能编码、功能名称 | 单选（`computeResult`/`okPressed`） | `FuncInfo.getFuncCode()`（编码）；显示名可作详情 | **Table + 顶部搜索框**（官方 TableViewer，符合） |
| 模块参照 | `com.yonyou.uapstudio.editors.systempletbase.dialog.ModuleSelDialog extends AbstractTableFilterDialog` | 传入 `List<ModuleInfo>` | 通用基类 `AbstractTableFilterDialog`：`txt_search` + `TableViewer` + `ModifyListener` + `doFilter` + `filtedList`；子类只提供 `getTableColumn()`/`createTableLabelProvider()` | 由子类提供 | 单选 | `getSelectedObj()` | **Table + 顶部搜索框**（官方 TableViewer，符合） |

#### 1.3.1 弹框交互形态总览（用户明确要求，优先于官方原样）

用户原话（team-lead 转达）：「发布功能的 弹框里的 输入框的参照，应该是点击后 是一个 table table 上面有个input是快速搜索过滤框 这种，而且 应用注册，菜单注册 这类 参照 他们是有上下级的 应该渲染成为树形参照（我说的插件界面哈 不是插件这个功能 到时候生成的代码的）」。

**这是插件界面改造，不是插件生成代码改造**：本规格所有 Table/Tree 弹框要求只作用于 IDEA 插件自身的对话框与单元格编辑器，不改变 `BmfSwingNodePlan` / `CodeTemplates` 等生成产物，也不改任何 `.tpl` 模板。

**统一交互骨架（UI 基准见 §3.0，照搬 `BmfLcdpReferencePicker`）**：点击输入框旁参照按钮（文件夹图标）→ 打开 `DialogWrapper` 模态弹框 → **顶部常驻 `SearchTextField` 快速搜索过滤框 + 「重新加载」按钮**（130ms `Timer` 去抖） → **下方结果区**。结果区形态按数据是否有上下级分为两类：

| 形态 | 适用参照 | 结果区控件 | 列 / 节点 | 过滤要求 | 回写 |
|---|---|---|---|---|---|
| **Table + 顶部搜索框** | 上级功能编码（`FunCodeTreeDialog` 按用户要求改 Table）、功能编码、组织类型、模块、元数据实体/`.bmf`、业务组件、多语资源 ID、BPF 单元格参照 | `JBTable` + `setAutoCreateRowSorter(true)` | 三列「编码 / 名称 / 位置」（宽度 140/230/300；`.bmf` 映射为 文件名 / 路径 / 位置） | 编码或名称子串即时过滤；空串显示全部 | `PickerItem.key`（编码/主键），`label` 仅展示 |
| **Tree + 顶部搜索框** | **应用注册（`sm_funcregister`）**、**菜单注册 / 菜单编码 / 上级菜单（`sm_menuitemreg`）** | `com.intellij.ui.treeStructure.Tree`，可展开/折叠 | 树节点显示「编码 + 名称」，可带详情 | 按编码/名称过滤，**保留命中节点的祖先路径**（父节点不匹配但子节点命中时仍显示祖先链），过滤后自动展开命中路径 | `PickerItem.key`（编码/主键）；菜单参照可同时回填显示名 |

**与官方原样的差异处理（以用户要求为准）**：
- `FunCodeTreeDialog` 反编译为 `ListViewer + 搜索`，但用户明确要求插件 UI 用 **Table**，故本文按 Table 标注；官方实现仅作数据源与过滤维度参考。
- `MenuItemTreeDialog` 官方即 `TreeViewer` 菜单树，与用户要求一致，**保留 Tree**。
- `ModuleSelDialog` 官方即 `TableViewer`，**保留 Table**。
- `MetaFileListDialog` 官方为文件名/路径列表，插件 UI 统一为 **Table + 顶部搜索框**。

**我们现状（差距）**：`BmfSwingPublishDialog.databaseLookup()`（第 291–360 行）是**两步模态**：先 `Messages.showInputDialog("输入编码或名称筛选")`，再 `Messages.showChooseDialog` 选一个字符串数组；没有搜索框常驻、没有列、上限 `setMaxRows(200)`、结果一次成数组显示。三个字段 `parentFunction`/`organization`/`menuParent` 用了它；`module`/`moduleCode`/`menuCode`/`basePackage`/`output` 等仍是纯 `JBTextField`（第 59–68 行表单第 244–258 行）。本次改造目标是用 §3 的两种弹框替换这套两步模态。

### 1.4 生成产物差异（[A/B] 官方 vs 我们）

| 官方生成项 [B]（`CommonResGeneResultPages_14..30`） | 我们是否生成 |
|---|---|
| 代码资源文件（两次出现） | 生成 Java 代码（`BmfSwingNodePlan` + `CodeTemplates`） |
| 菜单注册脚本 | 部分：注册 SQL 中写 `sm_menuitemreg`（`BmfSwingNodePlan` 第 164 行附近 `sm_funcregister`/`sm_paramregister`） |
| 查询模板脚本 | **未找到**对应生成 |
| 打印模板脚本 | **未找到**（我们只有 `printCode`/`printName` 文本字段） |
| 单据类型脚本 | 部分：features 有 `billRegistration`，但未见独立脚本 |
| 单据号编码规则脚本 | **未找到**（只有 `billNumberRule` 文本字段） |
| 单据模板脚本 | 部分：`billTemplate` 文本字段 |
| 功能注册模型文件 + 菜单注册模型文件（[B] `FunMenuModelGenAction_2/_3`） | **未生成** |
| 多语资源（功能/菜单资源 ID、名称、翻译，[B] `MultiLanguagePage_9..17`） | 仅有 `functionResource`/`menuResource`/`functionTranslation`/`menuTranslation` 文本字段，未生成独立多语资源文件 |
| 我们的 `register.sql` / `delete.sql` / `node-config.xml` | 官方未见同名产物（官方是「注册脚本 + 模板脚本」体系） |

> 结论：生成产物**不一致**。本次用户诉求聚焦「控件对齐」，产物对齐建议列为 P1/P2，不在本规格的实现任务里强推。

### 1.5 逐字段改造映射表（BMF 发布对话框）

| 官方标签 / 语义 | 我们字段（文件行号） | 现控件 | 目标控件 | 选项值 / 参照数据源 | **弹框形态** | 搜索要求 | 优先级 |
|---|---|---|---|---|---|---|---|
| 功能编码 | `code`（`BmfSwingPublishDialog.java:59`，表单 `:244`） | JBTextField | `TextFieldWithBrowseButton` + 可搜索参照 | `sm_funcregister`：现有模板 `parent-functions.sql` 的 `cfunid/funcode/fun_name` | **Table + 顶部搜索框** | 弹框内常驻搜索框，编码+名称模糊 | P0 |
| 功能名称 | `name`（`:60`, `:245`） | JBTextField | 保持文本（官方为 Text，随功能编码可回填） | — | —（非参照） | — | P2 |
| 模块名 / 模块编码 | `module`/`moduleCode`（`:61-62`, `:246-247`） | JBTextField | 可搜索参照（模块） | 项目 Excel/元数据模块表；可复用 `ModuleSelDialog` 思路 | **Table + 顶部搜索框** | 搜索框 + 列表 | P1 |
| 上级节点编码 | `parentFunction`（`:63`, `:248`） | `JBTextField` + 「查找…」两步模态（`:291-360`） | `TextFieldWithBrowseButton` + 搜索参照弹框 | `parent-functions.sql.tpl` → `cfunid, funcode, fun_name`（回写 **cfunid 主键编码**） | **Table + 顶部搜索框**（`FunCodeTreeDialog` 按用户要求改 Table） | 常驻搜索框，编码/名称双维，含 organization 过滤 | P0 |
| 应用注册（功能注册表层级浏览） | 无独立字段；建议与 `code` 共用 `TextFieldWithBrowseButton`，增加「应用注册树」参照入口 | — | `TextFieldWithBrowseButton` + 树形参照 | `sm_funcregister`（`cfunid/funcode/fun_name`），按父子关系构建层级 | **Tree + 顶部搜索框** | 编码/名称过滤 + **保留祖先路径** | P1 |
| 组织类型 | `organization`（`:64`, `:249`） | 同上两步模态 | `ComboBox`（DB 加载后可选）+ 允许「浏览」搜索 | `organization-types.sql.tpl` → `pk_orgtype, code, displayname`（回写 **code 或 pk**，需拍板） | ComboBox（下拉过滤）+ 浏览时 **Table + 顶部搜索框** | 下拉内搜索（编辑器可键入过滤） | P0 |
| 菜单编码（可选） | `menuCode`（`:65`, `:250`） | JBTextField | 可搜索参照（菜单注册） | `sm_menuitemreg`（`menu-groups.sql.tpl`） | **Tree + 顶部搜索框** | 常驻搜索框 + 树形展开/折叠，保留祖先路径 | P0 |
| 上级菜单 | `menuParent`（`:66`, `:251`） | 两步模态 | 可搜索参照（菜单树） | `menu-groups.sql.tpl` → `pk_menu, menuitemcode, menuitemname`（回写 **pk_menu**） | **Tree + 顶部搜索框** | 树形 + 搜索框，保留祖先路径 | P0 |
| Java 基础包名 / 输出目录 | `basePackage`（`:67`, `:252`）/ `output`（`:68`, `:253`） | 文本 / 文本+文件选择 | 保持（官方亦为文本/目录浏览） | — | —（非参照） | — | P2 |
| 功能点类型（新增） | 无 | — | `ComboBox` | 业务类功能、管理类功能、系统类功能、管理+业务类功能 **[C]** | —（下拉，非弹框） | 不需要 | P1 |
| 功能性质（新增） | 无 | — | `ComboBox` | 可执行功能、轻量级功能、附属功能 **[C]** | —（下拉，非弹框） | 不需要 | P1 |
| 是否启用（新增） | 无 | — | `JBCheckBox` | — | — | — | P1 |
| 元数据实体（新增） | 无（现由 `component`/`entity` 只读标签 `:241-242` 表示） | 只读标签 | `TextFieldWithBrowseButton` + `.bmf` 搜索弹框 | 项目内 `.bmf`（仿 `MetaFileListDialog` 名称/路径两列） | **Table + 顶部搜索框**（列：文件名 / 路径 / 位置） | 文件名/路径搜索 | P1 |
| 业务组件 | `extraFields["businessComponent"]`（`:104-108`, `:262-266`） | JBTextField | Combo + 搜索参照 | 当前元数据组件 | **Table + 顶部搜索框** | 搜索框 | P1 |
| 单据日期字段 | `extraFields["billDate"]` | JBTextField | Combo（枚举字段） | 主实体枚举字段 | —（下拉，非弹框） | — | P1 |
| 单据模板类型 | `extraFields["billTemplate"]` | JBTextField | Combo | 官方 `CommonScriptPage_7`「单据模板类型：」 | —（下拉，非弹框） | — | P1 |
| 功能/菜单资源 ID、翻译 | `functionResource`/`menuResource`/`functionTranslation`/`menuTranslation`（`:270-272`） | JBTextField | 搜索参照（资源 ID） | 多语资源表 | **Table + 顶部搜索框** | 搜索框 | P2 |
| 其余 20 个额外文本 | `extraFields`（`:104-108`） | JBTextField | 保持文本，除非用户截图指明 | — | —（非参照） | — | P2 |

> §1.5 所有「弹框形态」为 Table/Tree 的字段，均消费 §3 的 `SearchTablePickerDialog` / `SearchTreePickerDialog`，统一回写 `PickerItem.key`（编码/主键），`label` 仅展示；不因引入下拉/弹框而改变 `BmfSwingNodePlan` 的生成逻辑或 `.tpl` 模板（**只改控件不改模板/生成代码**）。

---

## §2 BPF 表格与属性面板：官方控件清单与改造映射

### 2.1 官方三张表（证据：`ncmdp.views.OperationView`，[A]）

`OperationCellModifer.colNames` 静态初始化（14 列，索引 0–13）：
```
0:""  1:名称  2:显示名称  3:类型样式  4:返回类型  5:返回聚合VO  6:自定义类名
7:可见性  8:事务  9:业务操作  10:描述  11:扩展标签  12:异常  13:resid
```
`setCellEditors` 数组构造（对应索引，[A] 字节码）：
```
0 (无编辑器/树节点) 1 TextCellEditor  2 TextCellEditor
3 MyComboboxCellEditor(MDPConstants.TYPE_STYLES)
4 TypeSelectCellEditor(NCMDPTool.getBaseTypes())   ← 参照弹框
5 CheckboxCellEditor 6 TextCellEditor
7 ComboBoxCellEditor(MDPConstants.VISIBILITYS)
8 ComboBoxCellEditor(MDPConstants.TRANSKINDS)
9 CheckboxCellEditor 10 TextCellEditor 11 TextCellEditor 12 TextCellEditor 13 TextCellEditor
```
`ParamCellModifer.colNames`（9 列）：
```
0:名称 1:显示名称 2:参数类型 3:聚合VO 4:自定义类名 5:类型样式 6:描述 7:扩展标签 8:日志类型
```
`setCellEditors`：
```
0 Text  1 Text  2 TypeSelectCellEditor(getBaseTypes())  ← 参照弹框
3 Checkbox  4 Text  5 MyComboboxCellEditor(TYPE_STYLES)  6 Text  7 Text
8 ComboBoxCellEditor(ParamTypeEnum.getAlltype())
```
实现类表 `ncmdp.views.opImpl.OpItfImplView` 列 [B]：名称、显示名称、全类名、类型、创建者、创建时间、描述、标签。

### 2.2 官方选项值（按出现顺序，[A]）

| 组 | 常量 | 值（顺序不可改） |
|---|---|---|
| 类型样式 | `MDPConstants.TYPE_STYLES` | `SINGLE`, `ARRAY`, `LIST`, `REF` |
| 可见性 | `MDPConstants.VISIBILITYS` | `public`, `protected`, `default`, `private` |
| 事务 | `MDPConstants.TRANSKINDS` | `NEVER`, `REQUIRED`, `SUPPORTS`, `MANDATORY`, `REQUIRES_NEW`, `NOT_SUPPORTED` |
| 日志类型 | `MDPConstants.LOG_TYPES` | `IGNORE`, `ADD`, `MODIFY`, `DELETE`, `OTHER` |
| 日志参数类型 | `ParamTypeEnum.getAlltype()` → `toString()` | 主实体VO、子实体VO、主实体主键、子实体主键、主实体差异VO、子实体差异VO、其他含主实体主键的结构、无关联关系（中文显示；底层 `type` 为 0..7） |

类型参照弹框：`ncmdp.ui.TypeSelectDialog extends TitleAreaDialog`，字段 `TreeViewer treeViwer` + `MDPExplorerTreeFilter treeFilter` → **树 + 过滤框**；标题/提示 [B]「类型选择对话框」「请选择需要的类型」「可选类型」「基本类型」；条目带 `[实体]/[值对象]/[枚举]` 后缀。回写的是**类型对象（编码/ID）**，不是显示名。单元格壳 `TypeSelectCellEditor`，带 `TypeSeleComp`（`CCombo` + 按钮）便于键盘输入。

### 2.3 官方属性面板（[A/B]）

- `ncmdp.views.OperationPropertyProvider` → 「服务属性」，`OperationPropertyView` + `OperationPropertyModifer`，列属性 `值`。
- `ncmdp.views.CellPropertiesView` 带过滤器：提示 [B]「输入过滤器文本」「可以根据名称，显示名称，字段名称搜索」——**属性面板也带搜索**。
- `ncmdp.views.busioperation.BusiOperationView` / `OperationSelectDilog`：业务操作选择弹框，列 [B] 名称、显示名称、操作接口、描述，主题「请选择操作」，支持「全选/不选」。

### 2.4 我们现有 `OPTIONS` 与官方逐组比对

`BpfWorkspace.java:42-49`：

| 组 | 我们当前值 | 官方值 | 是否一致 |
|---|---|---|---|
| `logtype` | ADD, MODIFY, DELETE, IGNORE | IGNORE, ADD, MODIFY, DELETE, OTHER | ❌ 顺序不同、缺 `OTHER`；且官方字段 `logtype` 用的是 `MDPConstants.LOG_TYPES` 五值。注意样例中 `logtype="ADD       "` 有尾空格，读取须 trim，未知值保留 |
| `transprop` | CMT, NOT_SUPPORT, NOT_REMOTE | 官方 `transprop` 见 `ncmdp/model/activity/messages_zh_CN.properties`「事务属性」；`MDPConstants` 中另见 `NONE/CMT/BMT` | ⚠️ 未完全对齐；建议 `NONE`, `CMT`, `BMT`（需实机确认是否为事务属性全集） |
| `transKind` | NEVER, REQUIRED, SUPPORTS, MANDATORY, REQUIRES_NEW, NOT_SUPPORTED | 完全相同（同顺序） | ✅ |
| `dataTypeStyle` | SINGLE, ARRAY, VO, AGGVO | SINGLE, ARRAY, LIST, REF | ❌ `VO`/`AGGVO` 应改为 `LIST`/`REF`（注意：这是**官方控件选项**，不等于样例里已存在的值；未知历史值必须只读保留，不得改写） |
| `visibility` | public, protected, default, private | 相同（同顺序） | ✅（样例里 `PUBLIC` 大写属历史值，读取 trim+大小写兼容、不改写） |
| `paramTypeForLog` | "0".."7" | 官方 8 个中文显示值，底层 0..7 | ⚠️ 值语义一致但显示应为中文标签 |
| `forBusinessEntity` | Y, N | 官方消息 `forBusinessEntity(Y/N)` 语义一致 | ✅ |

### 2.5 逐列改造映射表（BPF）

| 表名 | 列名 | 现控件 | 目标控件 | 选项值 / 参照数据源 | 搜索要求 | 改动位置 |
|---|---|---|---|---|---|---|
| 方法定义 | 名称 | 文本 | 文本（保持） | — | — | `BpfInterfaceView.java:33` |
| 方法定义 | 显示名称 | 文本 | 文本（保持） | — | — | `:33` |
| 方法定义 | 类型样式 | 文本 | Combo | `SINGLE, ARRAY, LIST, REF` | 可键入过滤 | `:33`，`BpfWorkspace.java:46` |
| 方法定义 | 返回类型 | 文本 | **参照弹框**（树 + 搜索） | 类型树：`NCMDPTool.getBaseTypes()` 语义 → 我们用项目内 BMF 实体/枚举/值对象 + 基本类型 | 常驻搜索框 + 树，回写类型编码/ID | `:34` |
| 方法定义 | 返回聚合VO | Checkbox | Checkbox（保持） | — | — | `:34` via `flag(...)` |
| 方法定义 | 自定义类 | 文本 | 文本（保持） | — | — | `:35` |
| 方法定义 | 可见性 | 文本 | Combo | `public, protected, default, private` | — | `:35`, `BpfWorkspace.java:47` |
| 方法定义 | 事务 | 文本 | Combo | `NEVER, REQUIRED, SUPPORTS, MANDATORY, REQUIRES_NEW, NOT_SUPPORTED` | — | `:36`, `BpfWorkspace.java:45` |
| 方法定义 | 业务操作 | Checkbox | Checkbox（保持） | — | — | `:36` |
| 方法定义 | 描述 / 扩展标识 / 异常 / resid | 文本 | 文本（保持） | — | — | `:37-38` |
| 参数定义 | 名称 / 显示名称 | 文本 | 文本（保持） | — | — | `:40` |
| 参数定义 | 参数类型 | 文本 | **参照弹框**（树 + 搜索） | 同「返回类型」 | 同「返回类型」 | `:40` |
| 参数定义 | 聚合VO | Checkbox | Checkbox（保持） | — | — | `:41` |
| 参数定义 | 自定义类 | 文本 | 文本（保持） | — | — | `:41` |
| 参数定义 | 类型样式 | 文本 | Combo | `SINGLE, ARRAY, LIST, REF` | — | `:42`, `BpfWorkspace.java:46` |
| 参数定义 | 日志类型（我们**缺列**） | 无 | Combo 新增列 | `IGNORE, ADD, MODIFY, DELETE, OTHER` | — | `BpfInterfaceView.java:39-43` 增列 |
| 参数定义 | 描述 / 扩展标识 / resid | 文本 | 文本（保持） | — | — | `:42-43` |
| 实现类定义 | 名称 / 显示名称 | 文本 | 文本（保持） | — | — | `:45` |
| 实现类定义 | 实现类（全类名） | 文本 | **参照弹框**（Java 类搜索） | 项目类 + NC HOME 类 | 常驻搜索框 | `:45` |
| 实现类定义 | 类型 | 文本 | Combo | `BusiOperation`, `OpInterface` 等实现类类型（需实机确认全集） | — | `:46` |
| 画布属性表 | `logtype`/`transKind`/`dataTypeStyle`/`visibility`/`paramTypeForLog` 等 | `ComboBox`（`BpfWorkspace.java:74-84`） | 保持 Combo，只改 `OPTIONS` 值与显示标签 | 见 §2.4 | — | `BpfWorkspace.java:42-49` |
| 属性面板 | 全表 | 文本 | 增加过滤框（名称/显示名称/字段编码） | — | 常驻搜索框 | `BpfWorkspace.java:65-84` 附近 |

### 2.6 实现建议（`BpfInterfaceView.Column` 扩展，**不要复制一份常量**）

1. 在 `BpfInterfaceView.java:108-118` 把 `Column` 从 `{label,key,flag}` 扩为
   `{label, key, Kind kind, String[] options}`，`enum Kind { TEXT, BOOL, ENUM, REF, READONLY }`；
   静态工厂改为 `text(label,key)` / `flag(label,key)` / `enumCol(label,key,optionsKey)` / `ref(label,key,refKind)`。
2. **唯一常量源**：把 `BpfWorkspace.OPTIONS` 改为 `static String[] options(String key)`（包可见）并在 `BpfInterfaceView` 直接调用；禁止在 `BpfInterfaceView` 里再写一份数组。修正 §2.4 中 `logtype`/`dataTypeStyle`/`transprop`/`paramTypeForLog` 四组。
3. `Grid.getCellEditor` 覆写（与 `BpfWorkspace.java:74-84` 同构，但按 `Column.kind`）：
   - `BOOL` → `DefaultCellEditor(new JCheckBox())`；
   - `ENUM` → `DefaultCellEditor(new ComboBox<>(options(key)))`，若当前值不在选项里则临时 `addItem(current)`（**未知历史值只读保留**）；
   - `REF` → 自定义 `AbstractCellEditor` + `TextFieldWithBrowseButton`，按钮打开 §3 的 `SearchTablePickerDialog`（BPF 单元格参照**一律用 Table 形态**，不用 Tree）；
   - `TEXT` → 交给 `super`；`READONLY` → `isCellEditable` 返回 false。
4. `getColumnClass`（`:194`）按 kind 返回 `Boolean.class`/`String.class`；`isCellEditable`（`:195`）改为 `column.kind != READONLY`；`setValueAt`（`:205-207`）保持走 `edit.change(node,key,value)`。
5. 搜索控件（**2021.2 可用**）：
   - 首选 `com.intellij.ui.SearchTextField`（项目已在 `BmfTypePicker`、`BmfLcdpReferencePicker`、`DictionaryLookupPanel` 中使用），配合 `javax.swing.Timer` **130ms** 去抖（与 UI 基准 `BmfLcdpReferencePicker` 一致）；
   - 结果用 `JBTable` + `setAutoCreateRowSorter(true)`，或 `com.intellij.ui.treeStructure.Tree`；
   - 可用 `com.intellij.ui.speedSearch.TreeSpeedSearch.installOn(tree)` / `ListSpeedSearch` 做键盘增量搜索（**需在 212 实机确认方法存在**；不确认就只用 `SearchTextField`，功能等价）；
   - 弹框外壳用 `DialogWrapper`（`setModal(true)`），单选回写编码，多选返回 `List<PickerItem>`；不要用 `Messages.showChooseDialog`（正是我们要替换的两步模态）。

### 2.7 BPF 一键自适应布局（既有要求，本次修订保留不变）

- BPF 画板「**一键恢复默认 + 比例记忆**」是已交付的既有规格：一键恢复把左大纲 / 中央画布 / 右属性 / 下方页签的比例复位到默认值；比例记忆在拖拽后记录用户比例并在下次打开时恢复。
- 实现约束（沿用既有约定）：`JBSplitter` 只监听 `"proportion"` 属性（`Splitter` 父类实际 fire 的名称），配合 `componentResized` 兜底；用 `getProportion()` / `setProportion()` 读写；**不得使用 `"dividerLocation"`**（那是 `JSplitPane` 的属性，写错会导致拖拽约束与比例缓存失效）。
- 本次 Table/Tree 参照弹框改造**只改控件**，不删除、不改写一键自适应布局的任何代码；T12 完成判据包含「一键自适应布局相关代码未被本任务改动」。

### 2.8 代码定制对话框（BmfLcdpDialog）参照改造规格（本轮新增范围）

**用户原话**：「代码定制你也要改 因为目前 他的 应用分类 上级菜单项这些 参照应该弹出来的表格 要是 树形表格显示，因为有上下级关系。」

**现状（team-lead 已核对，直接引用）**：
- `BmfLcdpDialog.java`：`:68` `appCategory = new BmfLcdpReferencePicker.Field()`（标签「应用分类」`:210`）；`:70` `menuParent = new BmfLcdpReferencePicker.Field()`（标签「上级菜单项」`:216`）；`:81` `userDefCategory = new BmfLcdpReferencePicker.Field()`（标签「用户定义属性组分类」`:242`）；`:339-344` 三字段 `bind(...)` 到 `applyReference(Kind.APP_CATEGORY / PARENT_MENU / USER_DEF_CATEGORY, ...)`；`:347-354` `applyReference` → `chooseReference`；`:356+` `chooseReference` 里 `new BmfLcdpReferencePicker(project, source, type, component, title)`；`:287` `PUBLISHED_APP`（从已发布应用新增）也用同一 picker；`:311/:314` 回填时同时写 `appCategory`/`menuParent`。
- `BmfLcdpReferences.java`：`:17` `enum Kind { APP_CATEGORY, PARENT_MENU, USER_DEF_CATEGORY, PUBLISHED_APP, ORG_TYPE }`；**关键证据** `:71` `return kind == Kind.PARENT_MENU || kind == Kind.APP_CATEGORY ? withPaths(choices, kind) : choices;` —— `APP_CATEGORY` 与 `PARENT_MENU` 已计算上级路径，数据层本就带层级信息，只是 picker 用 `JBTable` 平铺成三列；`:85` `boolean menu = kind == Kind.PARENT_MENU;`。
- `BmfLcdpReferencePicker.java`：当前普通 `JBTable`（`:30` `COLUMNS={"编码","名称","位置"}`、`:74` `new JBTable(rows)`），无树。

**逐 Kind 改造结论**：

| `Kind` | 字段 / 标签 | 数据是否有层级 | 目标弹框 | 说明 |
|---|---|---|---|---|
| `APP_CATEGORY` | `appCategory` /「应用分类」 | **有**（`:71` 已 `withPaths`） | **`SearchTreePickerDialog`**（树形表格 + 顶部搜索框） | 由 `withPaths` 的路径还原父子关系；可展开/折叠，过滤保留祖先路径 |
| `PARENT_MENU` | `menuParent` /「上级菜单项」 | **有**（`:71` 已 `withPaths`，`:85` 走 menu 分支） | **`SearchTreePickerDialog`**（树形表格 + 顶部搜索框） | 同上；与 BMF 发布弹框的菜单注册用同一形态 |
| `USER_DEF_CATEGORY` | `userDefCategory` /「用户定义属性组分类」 | **无证据**：`:71` 明确**不**走 `withPaths`，返回原始 `choices` | **`SearchTablePickerDialog`**（保持普通 Table + 顶部搜索框） | 结论：数据层不提供路径，按普通参照处理；除非实机确认其 SQL 返回父子列，否则不升级为树 |
| `PUBLISHED_APP` | 「从已发布应用新增…」 | 用户认可现状 | **保持 `BmfLcdpReferencePicker` 原样，不改** | 用户原话「这个参照弹框做的很不错」「样式做得好」，不改坏它；仅作为 UI 样板 |
| `ORG_TYPE` | 组织类型 | 无层级 | 普通下拉 / `SearchTablePickerDialog` | 沿用 §1.5 组织类型规则 |

**树节点如何从 path 还原父子关系**：`BmfLcdpReferences.withPaths(choices, kind)` 产出的 `Choice.path` 是上级路径串。实现时按路径分隔符切分（实机确认分隔符，通常为 `/` 或 `→`，**需在实现前从 `withPaths` 实际输出确认，不要猜**），逐级查找/创建父节点：若某级祖先不存在则补建占位节点（不可选中，`PickerItem.key` 为空），末级挂 `Choice` 对应的可选节点；`parentKey` 取切分后的父路径串。这样沿用 `PickerItem.parentKey` 通用契约，不必让 `editor/common` 依赖 `BmfLcdpReferences.Choice`。

**与通用组件的关系**：`BmfLcdpDialog` 不重造搜索弹框。`APP_CATEGORY`/`PARENT_MENU` 改调 §3.2 `SearchTreePickerDialog`（顶部 `SearchTextField` + 130ms 去抖 + 「重新加载」+ `Tree`），`USER_DEF_CATEGORY` 改调 §3.1 `SearchTablePickerDialog`；外层字段继续用 `BmfLcdpReferencePicker.Field` 式 `TextFieldWithBrowseButton`（或 §3.5 的通用 `PickerField`），选中后仍走 `applyReference` 回填编码。

**冲突红线（重要）**：`BmfLcdpDialog.java`、`BmfLcdpReferencePicker.java`、`BmfLcdpReferences.java` 此刻**正被另一个会话修改**（`git status` 显示 AM，且新增 `configuration-references.sql.tpl`、`parent-menu-location.sql.tpl` 两个模板）。实现本节改动前**必须先确认该会话已完成并拿到最终文件版本**；不得覆盖它新增的模板引用与 SQL 逻辑。本节**只读参考，不改 `BmfLcdpReferencePicker` 的行为**，也不改任何 `.tpl` 模板文件（只改控件的弹框形态）。

---

## §3 可复用搜索弹框组件清单与推荐方案

| 类 | 包 / 可见性 | 构造方式 | 搜索实现 | 能否直接给 BPF/BMF 发布复用 | 依赖 |
|---|---|---|---|---|---|
| `BmfLcdpReferencePicker` | `com.air.nc5dev.editor.bmf.publish.lcdp` · **final + package-private** | `BmfLcdpReferencePicker(Project, NCDataSourceVO, BmfLcdpReferences.Kind, String component, …)` | `SearchTextField` + 130ms `Timer` + `BmfLcdpReferences.search(...)`；列 `编码/名称/位置`；内嵌 `Field` 用 `TextFieldWithBrowseButton` | ❌ 跨包不可访问；**作为本规格唯一 UI 样板，照搬其外观与交互，不 import、不修改它** | IDEA `DialogWrapper`、`NCDataSourceVO`、数据库 |
| `BmfTypePicker` | `com.air.nc5dev.editor.bmf.canvas` · **package-private** | `BmfTypePicker(Project, VirtualFile bmf, BmfCanvasDocument document)` | `SearchTextField` + 180ms Timer + `Tree` 按来源分组过滤 | ❌ 跨包不可访问；可作**设计样板** | `BmfCanvasDocument`（BMF 私有模型） |
| `NcTargetChooser` | `com.air.nc5dev.editor.hints` · `public final` | 静态 `NcTargetChooser.openOrChoose(Project, String title, Collection<Target>)` | `JBPopupFactory.createPopupChooserBuilder(...).setTitle(...).setRenderer(...)`；**无搜索框** | ⚠️ 可复用外壳，但需自行加搜索 | `JBPopupFactory`, `ProjectUtil`, `LogUtil`, Hutool |
| `DictionaryLookupPanel` | `com.air.nc5dev.ui.datadictionary` · `public final` | `new DictionaryLookupPanel(Project, Supplier<NCDataSourceVO>, Supplier<DictionaryBackend>, String scopeLabel)` 或静态 `nc(...)` | 两个 `SearchTextField`（表查询 + 字段过滤）+ `AutoFitJBTable` + `DictionaryFieldsTable` | ⚠️ 过重（数据库字典专用），不建议直接复用 | `DictionaryBackend`, `NcVersionEnum`, `NCDataSourceVO` |
| `BmfRefInfoCatalog` | `com.air.nc5dev.editor.bmf.reference` · `public final` | 静态 `load(Project, boolean reload, Consumer<List<Entry>> ready)` | 仅数据加载，无 UI | ⚠️ 可作为参照数据源思路，不提供弹框 | `ProjectNCConfigUtil`, NCHOME |
| `DatabaseTargetPicker` | `com.air.nc5dev.editor.database` · 继承 IDEA `ComboBox` | `new DatabaseTargetPicker(Project)` | 下拉，无搜索 | ✅ 数据源选择器已可用，保留 | `DatabaseConnections` |

#### 3.0 UI 基准（用户点名指定，必须照搬，不要另起炉灶）

用户原话：「代码定制的 从已发布应用新增 这个参照弹框做的很不错 你可以参考下界面样式」；后又确认「特别是外层字段那个文件夹图标、点击打开参照的交互」。

**唯一 UI 样板**：`src/com/air/nc5dev/editor/bmf/publish/lcdp/BmfLcdpReferencePicker.java`（由 `BmfLcdpDialog.loadPublishedApplication()` `:281` → `chooseReference()` `:356` 调用；`BmfLcdpDialog.java:203-204` 的「从已发布应用新增…」按钮）。team-lead 已读过源码，以下为直接引用，实现时**照搬 UI 结构与交互细节**：

| 元素 | 样板实现（行号） | 通用组件照搬要求 |
|---|---|---|
| 外壳 | `extends DialogWrapper`，标题由构造参数传入；OK 文案「选择」(`:29, :84-85`) | 同：标题由调用方传，`setOKButtonText("选择")` |
| 搜索框 | `SearchTextField search = new SearchTextField(false)` (`:35`)；空提示「搜索编码、名称、上级路径或主键」(`:97`) | 同；通用提示可简化为「搜索编码、名称」 |
| 去抖 | `Timer searchDelay = new Timer(130, e -> filter())`，`setRepeats(false)` (`:38, :83`)；`search.addDocumentListener(new DocumentAdapter(){ textChanged -> searchDelay.restart() })` (`:108-115`) | **130ms、`setRepeats(false)`、DocumentAdapter 重启 Timer**，逐字照搬 |
| 回车 | `ActionListener` 立即 `filter()` 并选中第一行、请求焦点 (`:98-107`) | 照搬 |
| 重新加载 | 右上 `JButton`「重新加载」(`:37, :119`)，`load()` 走 `Task.Backgroundable` 后台取数 | 照搬；通用 `load()` 由 `SearchPickers` 后台取数 |
| 结果表 | `JBTable table = new JBTable(rows)` (`:74`)；`AbstractTableModel` (`:41-73`)；`COLUMNS={"编码","名称","位置"}` (`:30`)；编码=`Choice.code`、名称=`Choice.name`、位置=`path`（空或等于 name 时显示 `scope`） | 列与映射照搬：编码=`PickerItem.key`、名称=`PickerItem.label`、位置=`PickerItem.detail` |
| 表行为 | `SINGLE_SELECTION`、`setAutoCreateRowSorter(true)`、三列首选宽度 140/230/300 (`:120-124`) | 逐项照搬 |
| 确认 | 选中行才启用 OK (`:125, :87`)；双击行确认 (`:126` 起) | 照搬 |
| 外层字段 | `BmfLcdpReferencePicker.Field`（`:202` 起）用 `TextFieldWithBrowseButton`：显示编码、点文件夹图标开弹框、选中回填、带清空按钮 | 照搬为通用 `PickerField`（§3.5） |

**复用约束（红线）**：`BmfLcdpReferencePicker` 是 `final class` 且**包私有**（`com.air.nc5dev.editor.bmf.publish.lcdp`），**不能**被 `editor/common` 或 BPF import。通用组件只**照搬它的 UI 结构和交互细节**，数据模型换成通用 `PickerItem{key,label,detail,parentKey}`，**不依赖** `BmfLcdpReferences.Choice`、`NCDataSourceVO` 或数据库。该文件此刻正被另一会话修改（`git status` 显示 AM），**只读参考，实现时不得改这个类的行为**；`PUBLISHED_APP` 入口保持原样不改坏它。

**推荐方案（不要重复造轮子，也不要硬塞 BMF 私有类）**：
在 `com.air.nc5dev.editor.common`（该包已被 BPF/BMF 共同使用，且不含 BMF 私有模型依赖）新建**两种**通用可搜索参照弹框（用户明确要求 Table / Tree 两种形态），**外壳完全照搬 §3.0 样板，仅结果区 Table/Tree 不同**，共用 `PickerItem` 与 `SearchPickers`：

#### 3.1 `SearchTablePickerDialog`（普通参照 → Table + 顶部搜索框）
- 类声明：`public final class SearchTablePickerDialog extends DialogWrapper`
- 构造签名：`SearchTablePickerDialog(Project project, String title, List<PickerItem> items, boolean multi)`
- 结构（照搬 §3.0）：顶部 `SearchTextField search = new SearchTextField(false)` + `Timer(130)` `setRepeats(false)` + `DocumentAdapter.textChanged` 重启 + 右上「重新加载」JButton；下方 `JBTable`（`COLUMNS={"编码","名称","位置"}`，宽度 140/230/300，`setAutoCreateRowSorter(true)`，`SINGLE_SELECTION` 或多选）。
- 过滤：`key`/`label`/`detail` 子串即时过滤（样板为 `contains`），空串显示全部；回车立即过滤并选首行。
- 确认：选中行才启用 OK（`setOKButtonText("选择")`）；双击行确认。
- `okPressed()`：单选返回 1 个 `PickerItem`，多选返回列表；调用方取 `.key` 回写。
- `dispose()`：**必须停 Timer**，避免弹框关闭后仍触发 EDT 过滤（样板原类未显式停，通用组件按需补上，属允许的健壮性增强）。

#### 3.2 `SearchTreePickerDialog`（层级参照 → Tree + 顶部搜索框）
- 类声明：`public final class SearchTreePickerDialog extends DialogWrapper`
- 构造签名：`SearchTreePickerDialog(Project project, String title, List<PickerItem> items, boolean multi)`；`PickerItem.parentKey` 用于构建父子层级（`null`/空表示根节点）。
- 结构：**沿用 §3.0 同一套外壳**（同样的 `SearchTextField` + 130ms 去抖 + 「重新加载」按钮 + OK 文案「选择」+ 选中才启用 OK + 双击确认），**只把 `JBTable` 换成 `com.intellij.ui.treeStructure.Tree`**（可展开/折叠，`JTree` 原生支持）；不重新设计搜索框和按钮样式。
- 过滤：按 `key`/`label` 匹配命中节点；**过滤时保留命中节点的祖先路径**（父节点未命中但子孙命中时仍保留祖先链），过滤后自动展开命中路径以便定位。
- `okPressed()` / `dispose()`：同 §3.1，回写 `PickerItem.key`。

#### 3.3 共享值对象与数据源
- `PickerItem`：不可变值对象 `{String key, String label, String detail, String parentKey}`；`key`→列「编码」、`label`→列「名称」、`detail`→列「位置」，`parentKey` 仅供树形弹框构建层级，Table 弹框忽略。**回写永远是 `key`（编码/主键），`label` 只用于展示**，这与 UAP `FuncSelectionDialog` 回写 `funcCode`、`MenuItemTreeDialog` 同时回填编码+名称的语义一致。
- `SearchPickers`：静态工厂 `fromSql(Project, NCDataSourceVO, String sqlTemplate, String... params)`、`fromEnums(String[] values)`、`fromTypes(...)`、`fromTreeSql(...)`（按 `parentKey` 构建层级），后台 `Task.Backgroundable` 取数，EDT 更新模型（对应样板「重新加载」按钮）。

#### 3.5 外层字段控件 `PickerField`（照搬 `BmfLcdpReferencePicker.Field`）
- `public final class PickerField extends JPanel`，内部 `TextFieldWithBrowseButton`：显示编码、点文件夹图标打开 §3.1/§3.2 弹框、选中回填、带清空按钮；构造时传入 `Project` + 标题 + 数据源 + 形态（Table/Tree）。
- `getKey()` 返回当前编码（供 `request()` 取值），`setText(String)` 回填（兼容现有调用点）。
- 三处发布/代码定制/BPF 字段统一用它，保证「文件夹图标 → 搜索弹框」外观一致。

#### 3.4 消费者分工（必须按此消费）
| 消费者 | 使用弹框 | 字段 |
|---|---|---|
| `BmfSwingPublishDialog` | `SearchTablePickerDialog` | 功能编码、上级功能编码、组织类型（浏览时）、模块、元数据实体、业务组件、多语资源 ID |
| `BmfSwingPublishDialog` | `SearchTreePickerDialog` | **应用注册（`sm_funcregister`）**、**菜单注册 / 菜单编码 / 上级菜单（`sm_menuitemreg`）** |
| `BmfLcdpDialog`（代码定制） | `SearchTreePickerDialog` | **`APP_CATEGORY` 应用分类、`PARENT_MENU` 上级菜单项**（有上下级关系，见 §2.8） |
| `BmfLcdpDialog`（代码定制） | `SearchTablePickerDialog` | `USER_DEF_CATEGORY` 用户定义属性组分类（数据层无路径，见 §2.8） |
| `BmfLcdpDialog`（代码定制） | **保持 `BmfLcdpReferencePicker` 原样** | `PUBLISHED_APP` 从已发布应用新增（用户认可现状，不改坏它） |
| `BpfInterfaceView` 的 `REF` 单元格 | `SearchTablePickerDialog` | 返回类型、参数类型、实现类（**BPF 单元格参照一律 Table**，无层级树需求） |
| 未来 `BpfSwingPublishDialog` | 按字段是否有层级选择 | 同发布对话框规则 |

- **JRebel**：所有 Swing 组件在构造函数体内 `new`，字段不写初始化器。
- JBSplitter 若涉及，沿用已修正的 `"proportion"` 属性监听（不是 `"dividerLocation"`）。

---

## §4 实现任务分解（按依赖顺序）

> 全部任务在当前任务（只读调研）完成后由工程师执行；本节仅给顺序与边界。

### T10 通用搜索参照弹框（P0，无依赖）
- 新建 `src/com/air/nc5dev/editor/common/` 下：`SearchTablePickerDialog.java`、`SearchTreePickerDialog.java`、`PickerItem.java`、`SearchPickers.java`、`PickerField.java`（§3.0–3.5）。
- 内容：**外壳逐项照搬 §3.0 UI 样板 `BmfLcdpReferencePicker`**——`DialogWrapper` 标题由调用方传、OK 文案「选择」、`SearchTextField(false)` + 130ms `Timer(setRepeats(false))` + `DocumentAdapter` 重启 + 回车立即过滤选首行 + 右上「重新加载」按钮（`Task.Backgroundable`）；结果区 Table 用 `JBTable`（列「编码/名称/位置」宽度 140/230/300 + `setAutoCreateRowSorter(true)`），Tree 用 `com.intellij.ui.treeStructure.Tree`（可展开/折叠 + 按 `parentKey` 构建层级）；选中行才启用 OK、双击确认；外层 `PickerField` 照搬 `Field` 的 `TextFieldWithBrowseButton`（文件夹图标 / 回填 / 清空）。无 BMF 私有 import。
- 完成判据：
  1. **两种弹框都能用**，在 2021.2 编译通过；外观/交互与 `BmfLcdpReferencePicker` 截图对照一致（搜索框、130ms 去抖、重新加载按钮、三列列宽、OK「选择」、选中启用、双击确认、文件夹图标）；
  2. 搜索输入**即时过滤**（Table 按编码/名称/位置，Tree 按编码/名称且**保留命中节点祖先路径**并自动展开命中链）；
  3. 弹框关闭时**停 Timer**（`dispose()` 覆盖），无 EDT 残留过滤；
  4. 回写统一为 `PickerItem.key`，`label` 仅展示；
  5. `grep -R "import com.air.nc5dev.editor.bmf" editor/common` 为空；
  6. `BmfLcdpReferencePicker.java` 本身**未被本任务改动**（只读参考）。

### T11 BMF 发布对话框控件改造（P0，依赖 T10）
- 修改 `src/com/air/nc5dev/editor/bmf/publish/swing/BmfSwingPublishDialog.java`：仅 `:59-68` 字段声明（改为 `TextFieldWithBrowseButton`）、`:228-281` `createCenterPanel()`（表单标签与控件）、`:291-360` `databaseLookup()`（改为按字段形态调 §3 弹框）、`:412-417` `request()`（从控件取 `key`）。
- **弹框消费分工（必须遵守）**：功能编码、上级功能编码、组织类型（浏览参照）、模块、元数据实体、业务组件、多语资源 ID → `SearchTablePickerDialog`；**应用注册（`sm_funcregister`）、菜单注册/菜单编码/上级菜单（`sm_menuitemreg`）→ `SearchTreePickerDialog`**。两类弹框顶部都必须有搜索框。
- 可选新建 `BmfSwingLookupSources.java`（同目录）承载三类 SQL 查询与选项常量，避免继续塞进对话框；树形数据由 `fromTreeSql(...)` 按 `parentKey` 构建。
- **冲突红线（必须避让）**：任务 #8「修复 Swing UI 委托缺失导致的对话框构造崩溃」正在改同一文件的**静态块**与 `open()` 的 `catch`（当前 `open()` 在 `:419-435`）。本任务**不得覆盖**静态块、`open()` 及其 catch；只改上文列出的 4 段。合并时先取 #8 的最终版本再叠加。
- 完成判据：原两步模态字段变为常驻搜索弹框；Table/Tree 按字段分工正确且都带顶部搜索；树形参照可展开/折叠、过滤保留祖先路径；回写仍是编码/主键；结果保留 `setMaxRows(200)` 由游标翻页/搜索缩小，而非静默截断；`open()` 与静态块与 #8 版本逐字一致。

### T12 BPF 表格列控件改造（P0，依赖 T10）
- 修改 `src/com/air/nc5dev/editor/bpf/BpfInterfaceView.java`（`:32-46` 列定义、`:100-118` Column、`:194-207` 三个模型方法）、`src/com/air/nc5dev/editor/bpf/BpfWorkspace.java`（`:42-49` OPTIONS 修正 + 暴露 `options(String)`）；新建 `BpfCellEditors.java`。
- **弹框消费分工**：返回类型、参数类型、实现类三个 `REF` 单元格**统一用 `SearchTablePickerDialog`**（BPF 单元格参照无层级需求，不用 Tree）。
- **一键自适应布局必须保留**：BPF 画板「一键恢复默认 + 比例记忆」属既有要求，本次只改表格单元格控件，**不删除、不改写布局逻辑**；若涉及 `JBSplitter`，继续监听 `"proportion"`（不是 `"dividerLocation"`）。
- 完成判据：方法定义 7/参数定义 3 个枚举列为 Combo；返回类型/参数类型/实现类为可搜索 Table 参照；`OPTIONS` 五组差异按 §2.4 修正；未知历史值显示保留且不被规范化改写；`grep` 确认没有第二份选项常量；一键自适应布局相关代码未被本任务改动。

### T13 属性面板搜索与实现类类型（P1，依赖 T10/T12）
- `BpfWorkspace.java` 属性表增加过滤框；补实现类「类型」Combo；补参数「日志类型」列。
- 完成判据：过滤按名称/显示名称/编码三维度；新增列不破坏 XML 往返。

### T15 代码定制对话框参照改造（P0，依赖 T10，按 §2.8）
- 修改 `src/com/air/nc5dev/editor/bmf/publish/lcdp/BmfLcdpDialog.java`：`appCategory`（`:68`）/ `menuParent`（`:70`）改调 §3.2 `SearchTreePickerDialog`（树形表格 + 顶部搜索框）；`userDefCategory`（`:81`）改调 §3.1 `SearchTablePickerDialog`；`:339-344` 的 `bind` / `:347-354` 的 `applyReference` 按 Kind 分流；`:311/:314` 回填逻辑保留。**`PUBLISHED_APP`（`:287` 从已发布应用新增）保持 `BmfLcdpReferencePicker` 原样不改。**
- 树节点构建：用 `BmfLcdpReferences.withPaths(...)`（`:71` 已对 `APP_CATEGORY`/`PARENT_MENU` 产出 `path`）按路径分隔符切分还原父子，末级挂可选节点，祖先缺失补占位节点；分隔符须从 `withPaths` 实际输出确认，不猜。
- **冲突红线（重要，必须先处理）**：`BmfLcdpDialog.java`、`BmfLcdpReferencePicker.java`、`BmfLcdpReferences.java` 正被另一会话修改（`git status` 为 AM，并新增 `configuration-references.sql.tpl`、`parent-menu-location.sql.tpl`）。**实现前先确认该会话完成并取其最终版本**，不得覆盖新增模板引用与 SQL 逻辑；**不改任何 `.tpl` 模板文件，不改 `BmfLcdpReferencePicker` 行为**。
- 完成判据：应用分类/上级菜单项为树形表格（可展开/折叠、过滤保留祖先路径、顶部搜索框 + 130ms 去抖 + 重新加载）；用户定义属性组分类为普通可搜索 Table；「从已发布应用新增」外观与行为未变；回填编码逻辑不回退；三个冲突文件与另一会话最终版本逐字合并无覆盖。

### 范围边界（非任务，本规格不派发）
- **只改控件不改模板**：上述 T10–T13、T15 仅改 IDEA 插件自身 UI（对话框、单元格编辑器、属性表），**不改任何 `.tpl` 生成模板、不改 `BmfSwingNodePlan` / `CodeTemplates` 的生成逻辑、不改插件生成的代码**。§1.4 的生成产物差异仅作记录。
- 用户原话明确：「我说的插件界面哈 不是插件这个功能 到时候生成的代码的」。
- 如需对齐生成产物（原 T14 内容），需用户先确认并单独排期，不属于本次「控件照抄官方」任务。

---

## §5 风险与待确认项

1. **【最重要】官方界面定位不确定**：全盘未找到「重量端」字样或同名向导页。§1 是按字段/中文标签匹配的结果，**请用户用截图确认**是否就是 `FuncAndMenuModelPage` / `CommonBeanPage`；若不是，需重做映射，切勿据本文直接写死字段。
2. **功能性质 / 功能点类型 的选项归属为 [C]**：7 个文案已确定，但「哪 3 项属于功能性质、哪 4 项属于功能点类型」是按字节码数组顺序推断，需实机确认。
3. **`transprop` 选项未完全确认**：`MDPConstants` 中可见 `NONE/CMT/BMT`，而我们用 `CMT/NOT_SUPPORT/NOT_REMOTE`；需用户确认以哪套为准，避免写坏历史文件。
4. **未知值兼容**：`dataTypeStyle` 官方选项含 `LIST/REF`，样例中可能存在 `VO/AGGVO` 等历史值；必须「未知值只读保留、不改写」，不能因改成下拉就把原值归一化。
5. **类型参照数据源**：官方 `NCMDPTool.getBaseTypes()` 依赖 UAP 元数据环境；IDEA 插件没有等价运行时。建议数据源降级为「当前工程 BMF 实体/枚举 + 基本类型 + 自定义类」，需用户确认范围。
6. **2021.2 API 实机确认**：`TreeSpeedSearch.installOn` / `ListSpeedSearch` 的具体签名未在本次只读调研中验证；建议先用 `SearchTextField` 保证可用，确认后再加键盘增量搜索。
7. **与任务 #8 的合并冲突**：见 T11 红线。若 #8 尚未合入，T11 必须等 #8 完成后再改同一文件。
8. **【新增】代码定制三文件的合并冲突**：`BmfLcdpDialog.java`、`BmfLcdpReferencePicker.java`、`BmfLcdpReferences.java` 正被另一会话修改（AM，含两个新增 `.tpl`）。T15 必须等该会话完成、取最终版本后再改，禁止覆盖其新增模板引用与 SQL 逻辑；且 `BmfLcdpReferencePicker` 作为 UI 样板只读参考，不改行为，`PUBLISHED_APP` 入口不改坏。
9. **UI 样板边界**：`BmfLcdpReferencePicker` 为 final + 包私有，不能 import；通用组件只照搬外观/交互，数据用 `PickerItem`，不依赖 `Choice`/`NCDataSourceVO`/数据库。树节点 path 分隔符须从 `withPaths` 实际输出确认，不猜。
10. **JRebel**：所有新建 UI 组件在构造函数内 `new`，不在字段声明处初始化。
11. **不修改 `.bmf` 行为**：`plugin.xml` 与 BMF 画板本次不涉及；BPF 侧改动不得引入 BMF 私有类 import。
12. **本任务只读**：除本文外未创建/修改任何文件，未编译；实现与编译由工程师/用户完成。
