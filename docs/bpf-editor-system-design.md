# BPF 业务接口元数据编辑器 · 系统设计与实施蓝图

> 交付：架构师高见远（软件公司专家团）｜2026-12-08
> 状态：设计已定稿，供工程师按 T01→T05 批量实现
> 约束：**只读设计阶段不落盘代码**；实现阶段全部新建于 `com.air.nc5dev.editor.bpf`，`editor/bmf/` 零修改。

---

## 0. 主理人复核与事实修正（实现前必读）

以下 3 条由 team-lead 实机复核，优先级高于后文任何描述：

1. **BPF 样例文件确实存在，且数量充足。**
   架构师报告「本机全盘无 .bpf 样例」是其沙箱扫描范围受限所致，**结论错误**。
   - 主样例：`/e/runtimes/BIP2305_BAINUOYIYAO/modules/pu/METADATA/poarrive.bpf`（16819 字节，已逐行读过全文）
   - `BIP2305_BAINUOYIYAO/modules` 下共 **1241 个** `.bpf`；另有 `BIP2207_GTDC` 目录下大量样例。
   - 含特殊特征的代表样例（已确认存在）：
     - `modules/aim/METADATA/acceptancetype.bpf`（Reference / dependConnection / points）
     - `modules/aim/METADATA/evaluationscheme.bpf`
     - `modules/ampub/METADATA/beaconposition.bpf`
     - `modules/ampub/METADATA/facility_model.bpf`
   - 工程师**必须**用这些真实样例对 `BpfXmlSupport` + `BpfXmlWriter` 做「解析 → render → 再解析」语义往返回归，不得凭假设写死属性表。

2. **`JBSplitter` 属性监听必须用字面量 `"proportion"`，严禁 `"dividerLocation"`。**
   架构师报告第 0 节第 5 条引用了 BMF 源码注释里的 `dividerLocation 监听`，那是 BMF P0 未修复前的旧写法，且正是 QA 刚查出的 **BUG-1 根因**：`JBSplitter` 父类 `com.intellij.openapi.ui.Splitter` 只 fire `"proportion"`，从不 fire `"dividerLocation"`（后者属于 `JSplitPane`），写错会导致拖拽约束与比例缓存全部失效。
   BPF 的 `BpfSwing` / `BpfCanvasPanel` 一律：`addPropertyChangeListener("proportion", ...)` + `ComponentListener.componentResized` 兜底；**不要调用** `setMinProportion` / `setHonorComponentsMinimumSize`（212 不确定）。

3. **`plugin.xml` 实际追加位置（已核对当前工作树，架构师行号有偏差）**：
   - `<extensions defaultExtensionNs="com.intellij">` 起始于第 575 行；BMF 的两个 `<fileEditorProvider>` / `<editorTabTitleProvider>` / `<projectViewNodeDecorator>` / `<projectService>` 在 578-582 行；BMF `<fileType name="NC BMF" ...>` 在 **583-584 行**，指向 `com.air.nc5dev.editor.bmf.languageinfo.BmfMDPFileType`；随后第 586 行是 `<!-- 日志输出窗口服务注册 -->`。
   - `<applicationListeners>` 在 557-562 行（内含 BMF `ManualSave` 挂 `AnActionListener`、`UnsavedCloseGuard` 挂 `ProjectManagerListener`）；`<projectListeners>` 在 563-566 行（BMF `UnsavedCloseGuard` 挂 `FileEditorManagerListener$Before`）。
   - **追加时以语义锚点定位，不要硬依赖行号**（另一会话可能正在改此文件）。

---

## 1. 实现方案与框架选型

### 1.1 分层（单向依赖）
```
resources/META-INF/plugin.xml          注册（只追加）
   ↓
bpf/  BpfFileEditorProvider / BpfXmlViewFileEditorProvider   编辑器生命周期与入口
   ↓
bpf/session/BpfEditorSession          按 VirtualFile 共享草稿与 4 条通道
   ↓
bpf/save/BpfSaveService               保存编排（version+1、冲突、写盘、基线）
   ↓
bpf/model/* + bpf/parse/* + bpf/validation/* + bpf/undo/*   纯数据层（dom4j / JDK）
   ↓
bpf/canvas/* + bpf/inspector/* + bpf/tables/*               UI 层，只依赖 model + session
   ↓
editor/common/*                      横切工具（不依赖任何 bpf 模型）
bpf/ext/BpfExtensionPoints           P1 预留 SPI（只有接口，零实现）
```
架构模式：MVVM 变体 —— `BpfDocument`(dom4j Model) / `BpfEditorSession`(ViewModel 通道) / Swing 组件(View)；编辑器入口用 IDEA `FileEditorProvider` 适配。保存用「候选副本 + 快照比对」事务式命令，撤销用 `Command` 模式。

### 1.2 关键难点与选型理由
| 难点 | 方案 | 理由 |
|---|---|---|
| 未知标签/属性/文本/注释/命名空间必须保留 | dom4j `Element` 轻量包装（`BpfNode` 接口 + 各角色 wrapper），不做全量 POJO | POJO 映射天然丢未知内容；属性名大小写不一、属性顺序、空元素、standalone、无换行；`refoperation/@id == operation/@id`、parameter 无 id、按 sequence 排序，直接遍历 Element 最简；省掉 POJO↔DOM 双向同步层。代价：restore 后 Element 身份变化，必须用 `BpfRef` 稳定视图 key。 |
| dom4j `asXML()` 破坏格式 | `BpfSourceImage`（原文本画像）+ `BpfXmlWriter`（唯一文本产出器） | `asXML()` 只用于语义归一比较，**绝不用于生成写盘字节**；磁盘字节一律 `BpfXmlWriter.render()` → `BpfSourceImage.encode()`。 |
| 语义往返无损 + 格式尽量保持 | 三级策略（见 7.4） | Level-0 无改动直接返回原 bytes；Level-1 未改动子树原文片段复用；Level-2 兜底按画像全量重排。最低保证：编码/BOM/声明/EOL/缩进风格/未知节点属性文本注释 100% 不丢。 |
| IDEA 2021.2.1~2026 兼容 | 只用 212 已有且 BMF 已验证 API；禁 `setShowIndentGuides`/`setMinProportion`/`setHonorComponentsMinimumSize`；Java 11 | 已由源码逐条核实。 |
| 项目关闭 dispose 断言黑屏 | BPF 包内自建 `BpfProjectGuard.isClosingOrDisposed(Project)`；所有异步回调、commitDocument、setText 前后双重守卫 | 复刻 BMF 思路但**不 import 任何 BMF 类**。 |
| JRebel 热替换 | 所有 Swing/UI 对象在构造函数/方法体内 `new`，字段声明不带初始化器 | BMF 第 202 行 `new JPanel(...)` 是反例。 |
| 并行会话冲突 | BPF 只在 `editor/bpf/`、`editor/common/`、`editor/bpf/ext/` 新建；`editor/bmf/` 零修改；plugin.xml 3 处最小追加 | 不与 BMF 画板布局改造耦合。 |

### 1.3 「BPF 不依赖 BMF 私有类」强制落地
- **禁止 import**：`com.air.nc5dev.editor.bmf.*`（含 BmfCanvasDocument/BmfCanvasPanel/BmfCanvasGraph/BmfEditorSession/BmfFileEditorProvider/BmfXmlViewFileEditorProvider/BmfMDPFileType/BmfMDPIcons）、`com.air.nc5dev.util.meta.BmfValidationUtil`（BMF 语义专用）。
- **允许复用**：`com.air.nc5dev.ui.compoment.{AutoFitJBTable, TableColumnWidths, SimpleDialog}`、`com.air.nc5dev.util.meta.consts.MetaDataType`、`com.air.nc5dev.util.idea.LogUtil`、`org.dom4j 2.1.1`、`com.intellij.*`(212)、JDK 11。
- **交付自检**：`grep -R "import com.air.nc5dev.editor.bmf" src/com/air/nc5dev/editor/bpf` 必须无输出；`BpfFileType.getIcon()` 用 `AllIcons.FileTypes.Xml` 或 `null`。
- 通用工具新建到 `com.air.nc5dev.editor.common`（类名仍 `Bpf` 前缀）。

### 1.4 P0 / P1 边界
- P0 只实现 18 条，产出可独立编译的全量代码；**P0 代码里不出现任何 P1 实现类**。
- P1 通过 `BpfExtensionPoints` 预留：`PaletteFactory`、`CanvasOverlay`（连线/rulers/Reference 只读）、`ValidatorRule`、`OutlineNodeProvider`、`ReferenceView`；`BpfFieldCatalog.registerExtraSpecs()` 供后续扩展。画布把连线绘制抽象为 `CanvasOverlay` 接口，P0 零实现即可编译。

---

## 2. 完整文件列表（相对 `src/com/air/nc5dev/editor/bpf/`）

| # | 相对路径 | 职责 | 预估行 | 任务 |
|---|---|---|---|---|
| 1 | `resources/META-INF/plugin.xml` | **仅追加** 1 fileType + 2 provider + 1 tabTitle + 3 listener | +12 | T01 |
| 2 | `BpfFileType.java` | `.bpf` 的 `LanguageFileType(XMLLanguage)`，`INSTANCE` 单例 | 45 | T01 |
| 3 | `BpfContracts.java` | 常量 + `Workspace`/`Loader`/`XmlSource` 契约接口 + 静态注册位 | 70 | T01 |
| 4 | `BpfLoadResult.java` | 后台加载结果（raw bytes / text / sourceImage / ok / error） | 60 | T01 |
| 5 | `BpfSaveValidationDialog.java` | 非模态保存校验对话框，`Decision{VALID,FORCE,CANCEL}` | 110 | T01 |
| 6 | `BpfFileEditorProvider.java` | Provider + 内部 `BpfFileEditor` + `ManualSave`/`UnsavedTabTitle`/`UnsavedCloseGuard` + `isBpf` + 项目关闭判定 | 430 | T01 |
| 7 | `BpfXmlViewFileEditorProvider.java` | 独立 XML 页签（PSI 折叠、双向定位、高亮、应用） | 380 | T01 |
| 8 | `../common/BpfProjectGuard.java` | `isClosingOrDisposed(Project)` 自建等价判断（自有 `Key<Boolean>`） | 55 | T01 |
| 9 | `../common/BpfNotice.java` | 非模态错误/提示对话框 | 60 | T01 |
| 10 | `../common/BpfSwing.java` | EDT 调度、按钮/表头/**分隔器 `"proportion"` 监听 + componentResized 兜底** | 90 | T01 |
| 11 | `model/BpfNodeKind.java` | enum：COMPONENT/BUSIOPERATION/OPINTERFACE/OPERATION/PARAMETER/REFOPERATION/DEPENDCONNECTION/UNKNOWN | 45 | T02 |
| 12 | `model/BpfNode.java` | 节点接口（持有 `org.dom4j.Element`）+ 默认属性读写 | 70 | T02 |
| 13 | `model/BpfGenericNode.java` | 未知标签包装（Reference/busiactivity/opImpllist/rulers…只读保留） | 55 | T02 |
| 14 | `model/BpfComponent.java` | 根 component 包装（version/name/displayName…） | 70 | T02 |
| 15 | `model/BpfBusiOperation.java` | busioperation 包装 + `refoperationlist` 访问 | 95 | T02 |
| 16 | `model/BpfOpInterface.java` | opinterface 包装 + `operationlist`/`opImpllist` 访问 | 95 | T02 |
| 17 | `model/BpfOperation.java` | operation 包装 + `paramlist` 访问 | 105 | T02 |
| 18 | `model/BpfParameter.java` | parameter 包装（**无 id**，用 rowToken） | 85 | T02 |
| 19 | `model/BpfRefOperation.java` | refoperation 包装（`id=operation.id` 语义） | 65 | T02 |
| 20 | `model/BpfDependConnection.java` | dependConnection 只读包装（P0 不编辑） | 55 | T02 |
| 21 | `model/BpfNodeFactory.java` | 按标签名 wrap(Element) → 具体 wrapper | 75 | T02 |
| 22 | `model/BpfRef.java` | 稳定视图 key（kind + id/rowToken + ownerId） | 75 | T02 |
| 23 | `model/BpfDocument.java` | **草稿核心**：dom4j Document + SourceImage + dirtyKeys + rowTokens + CRUD + snapshot/restore | 430 | T02 |
| 24 | `util/BpfAttrs.java` | 大小写不敏感读 / trim / 保留原属性名写 / 未变不动 | 125 | T02 |
| 25 | `util/BpfIds.java` | 小写连字符 UUID + 文档内 id/引用属性全局唯一 | 70 | T02 |
| 26 | `util/BpfGeometry.java` | x/y/width/height 读写 + 缺省值 + clamp | 90 | T02 |
| 27 | `util/BpfEnums.java` | 枚举 trim + 大小写归一；未知值只读保留 | 115 | T02 |
| 28 | `parse/BpfSourceImage.java` | 原文本画像：raw/charset/BOM/声明/EOL/缩进/换行风格/trailingNewline | 145 | T03 |
| 29 | `parse/BpfXmlSupport.java` | 编码+BOM 识别、禁 DOCTYPE 的 SAXReader、canonical(asXML 仅比较)、escape | 135 | T03 |
| 30 | `parse/BpfXmlFragmentIndex.java` | 轻量标签扫描器，按文档先序对齐 Element → 原文片段 + 原属性顺序 | 155 | T03 |
| 31 | `parse/BpfXmlWriter.java` | **唯一文本产出器**：未改动子树原文复用 + 画像兜底重排 | 265 | T03 |
| 32 | `session/BpfEditorSession.java` | 按 VirtualFile 共享草稿；xml/reloaded/selection/baseline 四通道 + viewDraft/applyPendingXml | 235 | T03 |
| 33 | `validation/BpfIssue.java` | 校验问题（severity / BpfRef / message） | 60 | T03 |
| 34 | `validation/BpfValidator.java` | P0-11 全部规则 + 候选 XML 复检 | 235 | T03 |
| 35 | `undo/BpfCommand.java` | 命令接口 | 40 | T03 |
| 36 | `undo/BpfUndoManager.java` | 撤销栈 + 内嵌 `BpfSnapshotCommand` + 保存后重置基线 | 155 | T03 |
| 37 | `save/BpfSaveService.java` | 保存编排：commit→apply→脏判定→冲突→候选 version+1→校验→写盘→基线 | 225 | T03 |
| 38 | `canvas/BpfCanvasPanel.java` | 主容器：工具栏 + 左大纲 + 中央画布 + 右属性 + 下方三页签 + 状态栏；实现 `Workspace` | 520 | T04 |
| 39 | `canvas/BpfCanvasGraph.java` | 自绘 JComponent：两类节点、接口 `<<接口>>` 样式、选中/多选/拖动/缩放 | 400 | T04 |
| 40 | `canvas/BpfOutline.java` | 左大纲（组件/业务操作/接口分组，可收起） | 180 | T04 |
| 41 | `canvas/BpfStatusBar.java` | 版本 / 草稿状态 / 选中对象 / 校验错误数 | 110 | T04 |
| 42 | `inspector/BpfFieldSpec.java` | 字段元数据值对象（key/label/type/options/editable/preserveUnknown） | 70 | T04 |
| 43 | `inspector/BpfFieldCatalog.java` | 各类节点可编辑字段与表格列定义（中文标签对齐官方） | 195 | T04 |
| 44 | `inspector/BpfPropertyInspector.java` | 属性表单 + 布尔/枚举下拉 + 未知值只读 + 改后标脏 | 265 | T04 |
| 45 | `tables/BpfTableModel.java` | 通用表格模型，按 `BpfRef` 稳定行 key，不依赖 id | 185 | T04 |
| 46 | `tables/BpfDetailsPane.java` | 下方三页签 + 选中联动切换 | 225 | T04 |
| 47 | `tables/BpfRowActions.java` | 新增/删除/上下移动 + 自动写 operationID 与 sequence | 135 | T04 |
| 48 | `BpfChangeHighlighter.java` | 相对 baseline 的变更行高亮（行多重集） | 130 | T05 |
| 49 | `BpfSelectionCodec.java` | selection key 编解码 + 光标↔节点双向定位（parameter 用 path key） | 120 | T05 |
| 50 | `BpfImpactAnalysis.java` | 删除被引用方法/接口/业务操作前的影响分析 | 140 | T05 |
| 51 | `BpfUndoActions.java` | Ctrl+Z / Ctrl+Y / Ctrl+Shift+Z 与工具栏接线 | 95 | T05 |
| 52 | `ext/BpfExtensionPoints.java` | P1 预留 SPI（5 个嵌套接口 + 默认空注册表） | 90 | T05 |
| 53 | `BpfSmokeCheck.java` | 只读自检：格式往返、枚举兼容、UUID 唯一、禁止 import、plugin.xml diff | 110 | T05 |

合计 **53 个文件（约 7000 行）**，全部新建；`editor/bmf/` 下 **0 个文件被修改**。

### 2.1 `plugin.xml` 需追加的确切片段与位置
**位置 A**：`<extensions defaultExtensionNs="com.intellij">` 内，紧跟 BMF `<fileType ...>`（583-584）之后、`<!-- 日志输出窗口服务注册 -->`（586）之前：
```xml
        <!-- BPF 元数据画板：最小追加，不改动上方 BMF 注册。 -->
        <fileType name="NC BPF" language="XML" extensions="bpf" fieldName="INSTANCE"
                  implementationClass="com.air.nc5dev.editor.bpf.BpfFileType"/>
        <fileEditorProvider implementation="com.air.nc5dev.editor.bpf.BpfFileEditorProvider"/>
        <fileEditorProvider implementation="com.air.nc5dev.editor.bpf.BpfXmlViewFileEditorProvider"/>
        <editorTabTitleProvider implementation="com.air.nc5dev.editor.bpf.BpfFileEditorProvider$UnsavedTabTitle"/>
```
**位置 B**：`<applicationListeners>`（557-562）内，现有两个 BMF `<listener>` 之后：
```xml
        <listener class="com.air.nc5dev.editor.bpf.BpfFileEditorProvider$ManualSave"
                  topic="com.intellij.openapi.actionSystem.ex.AnActionListener"/>
        <listener class="com.air.nc5dev.editor.bpf.BpfFileEditorProvider$UnsavedCloseGuard"
                  topic="com.intellij.openapi.project.ProjectManagerListener"/>
```
**位置 C**：`<projectListeners>`（563-566）内：
```xml
        <listener class="com.air.nc5dev.editor.bpf.BpfFileEditorProvider$UnsavedCloseGuard"
                  topic="com.intellij.openapi.fileEditor.FileEditorManagerListener$Before"/>
```
**红线**：不重排/不重写任何已有节点；不动 `<idea-version>`（保持无 until-build）；不新增 `<action>`；`editorTabTitleProvider` 两个实现共存安全（各自对非本扩展名返回 `null`）；`ManualSave` 必须先判断当前选中编辑器**是否为 BPF 编辑器**，否则误触发 BMF 保存。

---

## 3. 类图（mermaid）
```mermaid
classDiagram
    direction TB
    class BpfNodeKind { <<enumeration>> COMPONENT BUSIOPERATION OPINTERFACE OPERATION PARAMETER REFOPERATION DEPENDCONNECTION UNKNOWN }
    class BpfNode { <<interface>> +BpfNodeKind kind() +Element element() +BpfRef ref() +String attr(String) +String raw(String) +boolean setAttr(String,String) +String label() }
    class BpfComponent { +long version() +String name() +void setName(String) }
    class BpfBusiOperation { +List~BpfRefOperation~ refs() +String logtype() +boolean needlog() }
    class BpfOpInterface { +List~BpfOperation~ operations() +String implClsName() +String transprop() }
    class BpfOperation { +List~BpfParameter~ parameters() +String dataTypeStyle() +String opItfID() }
    class BpfParameter { +String name() +int sequence() +String operationID() }
    class BpfRefOperation { +String id() +String opItfID() +String ownerElementID() }
    class BpfDependConnection { +String source() +String target() +String points() }
    class BpfGenericNode { +String tagName() }
    class BpfNodeFactory { +BpfNode wrap(Element el) }
    class BpfRef { +BpfNodeKind kind +String token +String ownerId +String value() +boolean isRowToken() }
    class BpfDocument { +Document xml +Element root +BpfSourceImage image +Set~BpfRef~ dirty +Map~Element,Long~ rowTokens +BpfComponent component() +List~BpfBusiOperation~ busiOperations() +List~BpfOpInterface~ opInterfaces() +List~BpfOperation~ operations(BpfOpInterface) +List~BpfParameter~ parameters(BpfOperation) +List~BpfRefOperation~ refOperations(BpfBusiOperation) +List~BpfDependConnection~ dependConnections() +BpfBusiOperation addBusiOperation(String,String,Point) +BpfOpInterface addOpInterface(String,String,Point) +BpfOperation addOperation(BpfOpInterface,String) +BpfParameter addParameter(BpfOperation,String) +BpfRefOperation link(BpfBusiOperation,BpfOperation) +void remove(BpfNode,boolean) +void moveUp(BpfNode) +void moveDown(BpfNode) +String currentXml() +String canonical() +long nextVersion() +String renderCandidate(long) +void restore(String) +void markSaved(String,byte[]) +BpfRef refOf(Element) +BpfNode find(BpfRef) }
    class BpfSourceImage { +byte[] raw +Charset charset +boolean bom +String declaration +String eol +String indent +boolean lineBreaksBetweenTags +boolean trailingNewline +BpfSourceImage detect(byte[],VirtualFile) +byte[] encode(String) }
    class BpfXmlSupport { +BpfLoadResult load(Project,VirtualFile) +Document secureParse(String) +String canonical(Document) +String escape(String) }
    class BpfXmlFragmentIndex { +BpfXmlFragmentIndex scan(String,Document) +String rawFragment(Element) +List~String~ attributeOrder(Element) }
    class BpfXmlWriter { +String render(BpfDocument) +String render(Document,BpfSourceImage,Set~BpfRef~) }
    class BpfEditorSession { +BpfEditorSession get(VirtualFile) +void publish(BpfWorkspace) +String currentXml() +void fireXmlChanged() +void fireXmlReloaded() +void setBaseline(String) +String baselineXml() +boolean setSelectedKey(String) +String selectedKey() +void registerWorkspace(BpfWorkspace) +void unregisterWorkspace(BpfWorkspace) +void recordViewEdit(String,String) +void clearViewEdit() +String viewDraft() +String viewBaseXml() +String applyPendingXml() +void addXmlListener(PropertyChangeListener) +void addXmlReloadListener(PropertyChangeListener) +void addSelectionListener(PropertyChangeListener) }
    class BpfWorkspace { <<interface>> +JComponent component() +boolean commitCell() +boolean isEditing() +String currentXml() +String renderCandidate() +List~String~ validate() +void applyXmlFromView(String) +void markSaved(String,byte[]) +void dispose() }
    class BpfSaveService { +String save(BpfFileEditor) +void checkUnchanged(Project,VirtualFile,byte[]) }
    class BpfValidator { +List~BpfIssue~ validate(BpfDocument) +List~BpfIssue~ validateCandidate(String) }
    class BpfIssue { +BpfSeverity severity +BpfRef ref +String message }
    class BpfSaveValidationDialog { +Decision confirm(Project,List~String~,String) }
    class BpfCommand { <<interface>> +void undo() +void redo() +String label() }
    class BpfSnapshotCommand { +String before +String after }
    class BpfUndoManager { +void push(BpfCommand) +void undo() +void redo() +void clear() +void setBaseline(String) +boolean canUndo() +boolean canRedo() }
    class BpfFileEditorProvider { +boolean accept(Project,VirtualFile) +FileEditor createEditor(Project,VirtualFile) +String getEditorTypeId() +FileEditorPolicy getPolicy() +boolean isClosingOrDisposed(Project) }
    class BpfFileEditor { +void save() +boolean isModified() +void dispose() }
    class BpfXmlViewFileEditorProvider { +FileEditor createEditor(Project,VirtualFile) }
    class BpfXmlViewFileEditor { +boolean isUsable() +void refresh() +void reloadFromCanvas() +void applyToCanvas() +void revealSelectedNode() +void updateChangeHighlights() }
    class BpfProjectGuard { +boolean isClosingOrDisposed(Project) +void markClosing(Project) }
    class BpfCanvasPanel { +void rebuildOutline() +void refreshRows() +void refreshProperties() +void markChanged() +void markSaved(String) }
    class BpfCanvasGraph { +void setZoom(int) +void select(Set~BpfRef~) +BpfRef hit(Point) +Map~BpfRef,Rectangle~ positions() }
    class BpfOutline { +void rebuild(BpfDocument) +void select(BpfRef) }
    class BpfStatusBar { +void update(long,boolean,BpfRef,int) }
    class BpfFieldSpec { +String key +String label +BpfFieldType type +String[] options +boolean editable }
    class BpfFieldCatalog { +List~BpfFieldSpec~ forKind(BpfNodeKind) +List~BpfFieldSpec~ columnsFor(BpfNodeKind) }
    class BpfPropertyInspector { +void show(BpfRef) +boolean commitCell() }
    class BpfTableModel { +BpfRef refAt(int) +int rowOf(BpfRef) +void refresh(List~BpfNode~) }
    class BpfDetailsPane { +void onSelection(BpfRef) +boolean commit() }
    class BpfRowActions { +void add() +void delete() +void moveUp() +void moveDown() }
    class BpfGeometry { +Rectangle of(Element) +void write(Element,Rectangle) }
    class BpfAttrs { +String get(Element,String) +boolean set(Element,String,String) +String actualName(Element,String) }
    class BpfIds { +String fresh(BpfDocument) }
    class BpfEnums { +String normalize(String,String) +boolean isKnown(String,String) }
    class BpfExtensionPoints { <<interface>> PaletteFactory CanvasOverlay ValidatorRule OutlineNodeProvider ReferenceView }
    BpfNode <|.. BpfComponent
    BpfNode <|.. BpfBusiOperation
    BpfNode <|.. BpfOpInterface
    BpfNode <|.. BpfOperation
    BpfNode <|.. BpfParameter
    BpfNode <|.. BpfRefOperation
    BpfNode <|.. BpfDependConnection
    BpfNode <|.. BpfGenericNode
    BpfNodeFactory ..> BpfNode : creates
    BpfNode ..> BpfRef : ref()
    BpfDocument *-- BpfSourceImage
    BpfDocument o-- BpfNode
    BpfDocument ..> BpfXmlWriter : render()
    BpfDocument ..> BpfXmlSupport : parse/restore
    BpfXmlWriter ..> BpfXmlFragmentIndex
    BpfXmlWriter ..> BpfSourceImage
    BpfXmlSupport ..> BpfLoadResult
    BpfDocument ..> BpfAttrs
    BpfDocument ..> BpfIds
    BpfDocument ..> BpfGeometry
    BpfDocument ..> BpfEnums
    BpfEditorSession o-- BpfWorkspace
    BpfFileEditorProvider *-- BpfFileEditor
    BpfFileEditorProvider ..> BpfEditorSession
    BpfFileEditorProvider ..> BpfSaveService
    BpfFileEditorProvider ..> BpfProjectGuard
    BpfXmlViewFileEditorProvider *-- BpfXmlViewFileEditor
    BpfXmlViewFileEditorProvider ..> BpfEditorSession
    BpfXmlViewFileEditorProvider ..> BpfProjectGuard
    BpfSaveService ..> BpfValidator
    BpfSaveService ..> BpfSaveValidationDialog
    BpfSaveService ..> BpfXmlWriter
    BpfSaveService ..> BpfUndoManager
    BpfValidator ..> BpfIssue
    BpfValidator ..> BpfExtensionPoints
    BpfCommand <|.. BpfSnapshotCommand
    BpfUndoManager o-- BpfCommand
    BpfWorkspace <|.. BpfCanvasPanel
    BpfCanvasPanel *-- BpfCanvasGraph
    BpfCanvasPanel *-- BpfOutline
    BpfCanvasPanel *-- BpfStatusBar
    BpfCanvasPanel *-- BpfPropertyInspector
    BpfCanvasPanel *-- BpfDetailsPane
    BpfCanvasPanel *-- BpfUndoManager
    BpfCanvasPanel ..> BpfDocument
    BpfCanvasGraph ..> BpfGeometry
    BpfPropertyInspector ..> BpfFieldCatalog
    BpfFieldCatalog o-- BpfFieldSpec
    BpfDetailsPane *-- BpfTableModel
    BpfDetailsPane *-- BpfRowActions
    BpfTableModel ..> BpfRef
```

### 3.1 核心方法签名补充
- `BpfNode`：`attr()` 大小写不敏感 + trim；`raw()` 不 trim；`setAttr()` 写回原属性名、值未变返回 false；`label()`。
- `BpfDocument.renderCandidate(long)` **在 `xml.clone()` 副本上** 加 version 后 `BpfXmlWriter.render()`，**绝不改活草稿**；`restore(String)` 保持 root 身份、只换属性与子节点 → UI 必须按 `BpfRef` 全量重建。
- `BpfParameter` **不提供 `id()`**；`ref()` 用 `param@<rowToken>@<operationId>`；`operationID`/`sequence` 由 `BpfRowActions` 维护。
- `link(bo, op)` 生成 `<refoperation id="<op.id>" opItfID="<itf.id>" ownerElementID="<bo.id>" componentID="<component.id>"/>` —— **id 即目标 operation.id**。
- `remove(node, cascadeRefs)`：删 operation 时按 `refoperation/@id` 反查摘除引用；删 opinterface 时经 `BpfImpactAnalysis` 提示。
- `BpfSourceImage.detect()`：编码优先级 = XML 声明 encoding → BOM → `file.getCharset()` → UTF-8；抽取 declaration（含 standalone）、eol、indent、lineBreaksBetweenTags、trailingNewline、bom。
- `BpfXmlSupport.secureParse()`：`SAXReader` + `setFeature("disallow-doctype-decl", true)` + 去 BOM；异常包装为可读信息（P0-18）。`canonical(Document)` = `asXML()`，**只用于比较**。
- `BpfXmlFragmentIndex.scan(text, doc)`：按文档先序与 dom4j 树对齐，记录每个 Element 的原文片段 `[start,end)` 与原属性名顺序；对齐失败返回 null（触发 Level-2）。
- `BpfEditorSession.applyPendingXml()`：`null`=成功，否则返回错误串；顺序 `viewDraft==null → return null` → `commitCell()` → 比对 `viewBaseXml` 与 `currentXml()` → `applyXmlFromView(viewDraft)` → `clearViewEdit()` → `fireXmlReloaded()`。
- `BpfValidator` 规则：空名称 / 重复方法名（同 opinterface 内 name 与 displayName 分别判重）/ 空参数名 / 空参数显示名 / 空参数类型 / 重复参数名（同 operation 内）/ 非法数值 / 非法枚举 / 悬空 refoperation / `SINGLE` 参数不得为聚合类型 / version 可解析为 long 且 ≥0 / 枚举归一后校验但**不改写未知值**。
- `BpfUndoManager.setBaseline()`：保存成功后清空两栈并设新基线，避免 version 变化被记成伪历史。
- `BpfSaveService.checkUnchanged()`：`disposed || !file.isValid() || !file.isWritable() || !Arrays.equals(snapshot, file.contentsToByteArray()) || FileDocumentManager.isDocumentUnsaved(...)` → 抛 `IOException`。
- `BpfFileEditorProvider.isBpf()` = `file != null && file.isValid() && !file.isDirectory() && "bpf".equalsIgnoreCase(file.getExtension())`；`getPolicy()=PLACE_BEFORE_DEFAULT_EDITOR`；`isClosingOrDisposed()` 委托 `BpfProjectGuard`（自有 `Key.create("nc.bpf.closing.project")`）。
- `BpfXmlViewFileEditor.isUsable()` = `!disposed && !editor.isDisposed() && !BpfProjectGuard.isClosingOrDisposed(project)`；**每个 commitDocument 前后各检查一次** + `try/catch(Throwable)`。
- `UnsavedCloseGuard.beforeFileClosed` 仅对 bpf 生效，取消关闭抛 `ProcessCanceledException`；`projectClosing` 只置标记，**绝不写文件**。

---

## 4. 时序图

### ① 打开 .bpf
```mermaid
sequenceDiagram
    autonumber
    actor U as 用户
    participant FEM as FileEditorManager
    participant P as BpfFileEditorProvider
    participant E as BpfFileEditor
    participant T as Task.Backgroundable
    participant L as BpfXmlSupport
    participant D as BpfDocument
    participant S as BpfEditorSession
    participant W as BpfCanvasPanel
    participant X as BpfXmlViewFileEditor
    U->>FEM: 双击 .bpf
    FEM->>P: accept(project, file)
    P-->>FEM: true 且 PLACE_BEFORE_DEFAULT_EDITOR
    FEM->>P: createEditor
    P->>E: new BpfFileEditor(project, file)
    E->>S: BpfEditorSession.get(file)
    E->>E: EDT 显示等待界面
    E->>T: queue()
    T->>T: file.contentsToByteArray()
    T->>L: detect(raw) 得到 BpfSourceImage
    L-->>T: charset BOM 声明 EOL 缩进
    T->>L: secureParse(text) 禁 DOCTYPE
    L-->>T: org.dom4j.Document
    T->>D: new BpfDocument(doc, image)
    T-->>E: onSuccess 回调
    E->>E: 守卫 disposed 或 closing 则直接返回
    E->>E: snapshot 保存原始 bytes
    E->>S: publish 并 setBaseline(canonical)
    E->>W: new BpfCanvasPanel
    E->>S: registerWorkspace(W)
    E->>E: replace(W) 替换等待界面
    S-->>X: fireXmlChanged 若 XML 视图已打开
    X->>S: currentXml 经 BpfXmlWriter.render
    X->>X: isUsable 守卫后程序化 setText 到 PSI Document
    Note over E,X: 解析失败走 onThrowable，显示可读错误并允许进入 XML 视图，草稿为 null 且禁止保存
```

### ② 画板编辑 → 标脏 → 刷新 XML 视图与高亮
```mermaid
sequenceDiagram
    autonumber
    actor U as 用户
    participant G as BpfCanvasGraph
    participant I as BpfPropertyInspector
    participant W as BpfCanvasPanel
    participant D as BpfDocument
    participant V as BpfValidator
    participant S as BpfEditorSession
    participant X as BpfXmlViewFileEditor
    participant H as BpfChangeHighlighter
    participant B as BpfStatusBar
    participant E as BpfFileEditor
    U->>G: 拖动或缩放节点 或 选中或多选
    G->>D: BpfGeometry 写回 x/y/width/height
    U->>I: 修改属性或表格单元格
    I->>W: commitCell
    W->>D: setAttr 保留原属性名大小写
    D->>D: 记录 dirtyKeys 与 changedProperties
    W->>V: validate(draft) 得到 BpfIssue 列表
    W->>W: markChanged 推入撤销栈
    W->>S: fireXmlChanged
    S-->>X: xml 通道事件
    X->>X: isUsable 守卫且无 viewDraft 才刷新
    X->>S: currentXml 经 BpfXmlWriter.render
    X->>X: programmatic 置位后 WriteCommandAction 内 setText
    X->>X: commitDocument 前后两次检查 project.isDisposed
    X->>X: CodeFoldingManager.updateFoldRegions
    X->>H: updateChangeHighlights(baselineXml, current)
    W->>B: 刷新版本 草稿状态 选中对象 错误数
    W->>E: changed 回调 setModified(true)
    Note over W,E: 仅置脏，绝不写盘
```

### ③ Ctrl+S 保存
```mermaid
sequenceDiagram
    autonumber
    actor U as 用户
    participant A as ManualSave
    participant E as BpfFileEditor
    participant W as BpfCanvasPanel
    participant S as BpfEditorSession
    participant SV as BpfSaveService
    participant V as BpfValidator
    participant D as BpfDocument
    participant WR as BpfXmlWriter
    participant DL as BpfSaveValidationDialog
    participant VFS as WriteCommandAction 与 VirtualFile
    U->>A: Ctrl+S 或 SaveAll
    A->>E: invokeLater 非模态 save
    E->>E: saving.compareAndSet(false,true) 防重入
    E->>W: commitCell 未结束单元格编辑则中止
    E->>S: applyPendingXml 应用 XML 视图未提交修改
    S->>W: applyXmlFromView 校验后重建 DOM 并按 key 恢复选中
    S-->>E: null 或 错误说明
    E->>E: 无 modified 且 draft 与 baseline 相同则提前返回
    E->>SV: save(project, file, draft, snapshot)
    SV->>SV: checkUnchanged 比对 snapshot 与 file.contentsToByteArray
    SV->>V: validate(draft) 得 BpfIssue 列表
    SV->>D: renderCandidate 在 clone 上 version+1
    D->>WR: render(candidateDoc, image, dirtyKeys)
    WR-->>SV: candidateXml 保留 BOM 声明 EOL 缩进与未知节点
    SV->>DL: confirm(project, errors, candidateXml)
    DL-->>SV: VALID 或 FORCE 或 CANCEL
    alt CANCEL 或只读 或磁盘已变化 或 XML 视图仍有未应用修改
        SV-->>E: 中止 草稿与 version 完全不变
    else 允许写入
        SV->>VFS: runWriteCommandAction 内二次 checkUnchanged
        VFS->>VFS: 再确认 validatedDraft 与 viewDraft 未变
        VFS->>VFS: file.setBinaryContent(BOM 加 text.getBytes(image.charset))
        VFS-->>SV: 写盘成功
        SV->>D: 回填 version 更新 snapshot markSaved
        SV->>S: setBaseline(canonical) 与 fireXmlReloaded
        SV->>E: setModified(false) 与 workspace.markSaved(version)
        SV->>E: saving 置回 false
    end
    Note over E,SV: 第二次 Ctrl+S 因 modified 为 false 且 baseline 相同而提前返回，version 不再递增
```

### ④ XML 视图编辑应用回画板
```mermaid
sequenceDiagram
    autonumber
    actor U as 用户
    participant X as BpfXmlViewFileEditor
    participant S as BpfEditorSession
    participant W as BpfCanvasPanel
    participant D as BpfDocument
    participant C as BpfSelectionCodec
    U->>X: 在 XML 视图键入
    X->>S: recordViewEdit(document.getText, renderedXml)
    X->>X: applyTimer 150ms 重启并更新变更高亮
    U->>X: 点击应用到画板 或 焦点离开
    X->>X: isUsable 守卫并 stop timer
    X->>S: applyPendingXml
    S->>W: commitCell 结束表格单元格编辑
    W->>S: 当前选中 BpfRef 交给 C 编码
    S->>W: applyXmlFromView(viewDraft)
    W->>D: secureParse 后 restore 快照并全量重建
    W->>C: 按 id 或 operationId 加 name 加 sequence 恢复选中
    W->>W: markChanged 记一条撤销点
    S->>S: clearViewEdit 并 fireXmlReloaded
    X->>X: reloadFromCanvas 强制归一文本 不受焦点保护影响
    Note over X,S: 任何一步 project 已 dispose 或关闭中则直接放弃，绝不 commitDocument
```

---

## 5. 有序任务列表（5 个任务）

> 用户明确「不编译、自行验证」，工程师按 T01→T05 一次性批量实现、最后交用户统一编译，不要中途编译。T01 的 Provider 以类名形式引用 T02–T04 的类；`BpfContracts` 预先定义契约接口与静态注册位。
> **Batch 1 = T01+T02+T03+T04**（P0 首版最小可用切片，覆盖 P0-01～13、15、16、18，**version / 格式保持 / 未保存守卫三条底线全部落地**）；**Batch 2 = T05**（补齐 P0-14 双向定位与变更高亮、P0-17 撤销 UI 接线、P0-07/10 删除影响分析，预留 P1 接口）。两批都只引用 P0 类，不引用任何 P1 实现类。

### T01 项目基础设施与插件注册（Batch 1）
- 依赖：无
- 文件：plugin.xml(仅追加)、BpfFileType、BpfContracts、BpfLoadResult、BpfSaveValidationDialog、BpfFileEditorProvider、BpfXmlViewFileEditorProvider、common/BpfProjectGuard、common/BpfNotice、common/BpfSwing（10 个）
- 要点：
  1. plugin.xml 按 2.1 三处最小追加，逐字不改其它节点。
  2. `BpfFileType extends LanguageFileType(XMLLanguage.INSTANCE)`，`getName()="NC BPF"`，`getIcon()` 用 `AllIcons.FileTypes.Xml`（**不得引用 BmfMDPIcons**）。
  3. `BpfContracts`：`EDITOR_TYPE_ID="nc-bpf-metadata"`、`XML_VIEW_TYPE_ID="nc-bpf-xml-view"`、`EXT="bpf"`；接口 `Workspace`/`Loader`/`XmlSource`；静态 `volatile Loader LOADER` 与 `volatile WorkspaceFactory FACTORY`。
  4. `BpfFileEditorProvider`：`isBpf()` 只认 bpf；`getPolicy()=PLACE_BEFORE_DEFAULT_EDITOR`；内部 `BpfFileEditor` 用 `Task.Backgroundable` 后台读 bytes（**不强制 UTF-8**，交给 `BpfLoadResult`/`BpfSourceImage`），`onSuccess/onThrowable/onCancel/onFinished` 全部守卫 `disposed || BpfProjectGuard.isClosingOrDisposed(project)`；等待界面 → 画布替换；`isModified()` 三态；`save()` 由 `BpfSaveService` 编排；`dispose()` 置 disposed、cancel indicator、注销并 dispose workspace。
  5. 三个嵌套类 `ManualSave`（**先判断选中编辑器是不是 BPF 编辑器**，是才 invokeLater 非模态保存）、`UnsavedTabTitle`（非 bpf 返回 null）、`UnsavedCloseGuard`（只检查 bpf，`beforeFileClosed` 取消抛 `ProcessCanceledException`，`canCloseProject` 汇总，`projectClosing` 只置标记不写文件）。
  6. `BpfXmlViewFileEditorProvider`：5 参 `createFileFromText(..., LocalTimeCounter.currentTime(), true)`；`setFoldingOutlineShown(true)` + `setIndentGuidesShown(true)`；`buildInitialFoldings` 在 EDT 组件 attach 后；`documentListener` 里 `runWriteAction(commitDocument)` + `updateFoldRegions`，**commitDocument 前后各一次 `isUsable()` 与 `project.isDisposed()` 检查**；`programmatic` AtomicBoolean 破回环；`dispose()` 停 timer、移除全部监听、`releaseFoldings`、`releaseEditor`；`isModified()` 恒 false。
  7. `BpfProjectGuard`：自有 `Key<Boolean> CLOSING_PROJECT`，**不 import 任何 BMF 类**。
  8. JRebel：所有 Swing 字段只声明不初始化，`new` 全在构造函数/方法体内；`DialogWrapper` 不在字段初始化器里 `init()`。
- 完成判据：plugin.xml diff 只剩新增的 1 fileType + 2 provider + 1 tabTitle + 3 listener；`grep -R "import com.air.nc5dev.editor.bmf" src/com/air/nc5dev/editor/bpf` 无输出；无 `setShowIndentGuides` / `setMinProportion` / `setHonorComponentsMinimumSize`；双击 .bpf 出现两个页签；.bmf 行为零变化；XML 损坏时显示可读错误且可切到 XML 视图。
- 覆盖：P0-01、P0-16、P0-18 + 底线「未保存守卫」。

### T02 数据层：DOM 包装模型与工具（Batch 1）
- 依赖：T01（仅 BpfContracts 常量/接口）
- 文件：model/* 13 个 + util/* 4 个（17 个）
- 要点：`BpfNodeKind` 枚举；`BpfNode` 接口 + 各角色 wrapper（只持有 `org.dom4j.Element`）；`BpfGenericNode` 兜住 Reference/busiactivity/opImpllist/rulers/未知节点；`BpfRef` 稳定视图 key；`BpfDocument` 实现解析草稿与 CRUD（新增生成小写连字符 UUID + componentID；**parameter 绝不生成 id**；`link()` 写 `refoperation/@id = operation.id`、`opItfID=itf.id`、`ownerElementID=bo.id`；删除级联/影响分析；`moveUp/moveDown` 重排并重写 sequence）；`snapshot/restore` 保持 root 身份；`nextVersion()` + `renderCandidate()` 在 clone 上 version+1；`canonical()` 只用于比较。util 四类实现大小写不敏感属性读写、原属性名保留、未知枚举只读、几何读写与 clamp、UUID 全局唯一。
- 完成判据：`BpfDocument` 不 import 任何 Swing/IDEA UI 类；parameter 元素上永远不出现 id；`refoperation/@id` 严格等于目标 `operation/@id`；`logtype="ADD       "` / `visibility="PUBLIC"` / `versiontype` 小写读取归一但**未改动时原属性不被重写**；未知标签/属性/文本/注释/空元素在 canonical 往返后全部仍在。
- 覆盖：P0-02、P0-06～10 模型层、P0-11 数据基础、P0-12 version 计算基础。

### T03 解析/序列化/会话/校验/撤销/保存（Batch 1）
- 依赖：T01、T02
- 文件：parse/* 4 + session/BpfEditorSession + validation/{BpfIssue,BpfValidator} + undo/{BpfCommand,BpfUndoManager} + save/BpfSaveService（10 个）
- 要点：
  1. `BpfSourceImage` + `BpfXmlSupport`：编码/BOM/声明/EOL/缩进画像；禁 DOCTYPE 的安全 SAXReader；异常降级为可读信息。
  2. `BpfXmlFragmentIndex` + `BpfXmlWriter`：实现 7.4 三级格式保持策略，**`BpfXmlWriter` 是 XML 视图与写盘的唯一文本产出器**；`asXML()` 只用于比较。
  3. `BpfEditorSession`：复制 BMF 四通道设计但完全独立（自有 key `nc.bpf.editor.session`），`currentXml()` 调 `render()` 而非 `asXML()`。
  4. `BpfValidator`：P0-11 全部规则 + 候选 XML 复检；`BpfIssue` 带 `BpfRef`。
  5. `BpfUndoManager` + `BpfSnapshotCommand`：XML 快照栈，`setBaseline()` 保存后重置。
  6. `BpfSaveService`：完整实现时序图③ —— saving 防重入、commitCell、applyPendingXml、脏判定兜底、checkUnchanged、候选副本 version+1、校验对话框、WriteCommandAction 内二次冲突检查、按 `BpfSourceImage.encode()` 写 bytes、成功后回填与基线刷新。
- 完成判据：**未做任何编辑时 `render()` 产出与原始 bytes 逐字节一致**（含 BOM/GBK/声明/无换行/属性顺序/尾随空格）；改一个属性后写盘，diff 只出现在该元素起始标签；成功保存后 version 严格 +1，**连续两次 Ctrl+S 只 +1**；取消/失败/只读/磁盘已变/XML 视图有未应用修改时草稿与 version 完全不变；`secureParse` 拒绝 DOCTYPE 且不静默丢节点。
- 覆盖：P0-11、12、13、17 引擎 + 底线「version」「格式保持」。

### T04 UI 层（Batch 1）
- 依赖：T01（BpfContracts.Workspace）、T02、T03
- 文件：canvas/* 4 + inspector/* 3 + tables/* 3（10 个）
- 要点：`BpfCanvasPanel` 实现 `Workspace`，用 3 条 `JBSplitter` 搭「工具栏 + 左大纲 + 中央画布 + 右属性 + 下方三页签 + 状态栏」，**`minimumSize` + `"proportion"` 监听 + `componentResized` 兜底，绝不调用 `setMinProportion`**；`BpfCanvasGraph` 按 x/y/width/height 渲染两类节点（接口用 `<<接口>>` 样式），支持单选/多选/拖动/缩放并写回几何；`BpfOutline` 分组；`BpfFieldCatalog` 定义可编辑字段（中文标签对齐官方）；`BpfPropertyInspector` 布尔/枚举下拉、未知值只读、改后标脏；`BpfTableModel` 用 `BpfRef` 稳定行 key；`BpfDetailsPane` 按选中切换页签（选中接口→方法定义+参数定义；选中业务操作→业务操作+关联方法；未选中→全部业务操作）；`BpfRowActions` 新增/删除/上下移动并自动写 operationID 与 sequence；`BpfStatusBar` 显示版本/草稿状态/选中对象/错误数。所有 UI 对象在构造函数内 new。
- 完成判据：`BpfCanvasPanel` 不 import 任何 editor/bmf 类；表格行 key 在 parameter 改名/改 sequence 后仍稳定；`commitCell()` 能结束编辑；拖拽写回的几何为合法非负整数；状态栏错误数与 BpfValidator 一致。
- 覆盖：P0-03、04、05、06～10 的 UI、P0-15、P0-14 基础部分。

### T05 第二批 P0 补齐 + P1 预留接口 + 全链路自检（Batch 2）
- 依赖：T01、T02、T03、T04
- 文件：BpfChangeHighlighter、BpfSelectionCodec、BpfImpactAnalysis、BpfUndoActions、ext/BpfExtensionPoints、BpfSmokeCheck（6 建）+ plugin.xml 最终复核
- 要点：`BpfChangeHighlighter` 行多重集对比 baseline 与当前文本，黄色标变更行、蓝色标定位行，重算前先移除旧 highlighter；`BpfSelectionCodec` 实现 `id:<id>` 与 `path:<operationId>/<paramName>#<sequence>` 两套 key，相等判断破回环；`BpfImpactAnalysis` 删除前列清单提示；`BpfUndoActions` 接 Ctrl+Z/Y/Shift+Z；`BpfExtensionPoints` 定义 5 个 P1 嵌套接口与默认空注册表（**零实现**）；`BpfSmokeCheck` 只读自检入口。
- 完成判据：选中画板节点时 XML 视图定位并高亮；XML 视图移动光标反选画板节点且不回环；变更高亮保存后归零；撤销在保存后基线重置；ext 包内只有接口；`BpfSmokeCheck` 全绿。
- 覆盖：P0-14、15、17、07/10 影响分析；P1 扩展点预留。

### 任务依赖图
```mermaid
graph TD
    T01[T01 基础设施与注册] --> T02[T02 数据层 DOM 包装模型]
    T01 --> T03[T03 解析序列化会话校验撤销保存]
    T01 --> T04[T04 UI 层]
    T02 --> T03
    T02 --> T04
    T03 --> T04
    T01 --> T05[T05 第二批 P0 与 P1 预留]
    T02 --> T05
    T03 --> T05
    T04 --> T05
```

---

## 6. 依赖包（不引入任何新第三方依赖）
| 依赖 | 来源 | 用途 | 新增 |
|---|---|---|---|
| `org.dom4j:dom4j` | `libs/dom4j-2.1.1.jar`（.iml 已挂 libs） | XML 解析、DOM 编辑、Document.clone、SAXReader | 否 |
| IntelliJ Platform SDK | `IU-212.5080.55`（provide 模块 PROVIDED） | FileEditorProvider / EditorFactory / PsiFileFactory / CodeFoldingManager / JBSplitter / DialogWrapper / AllIcons 等 | 否 |
| JDK 11 | `.idea/misc.xml` languageLevel=JDK_11 | Swing、NIO、UUID、Charset、AtomicBoolean | 否 |
| `ui.compoment.{AutoFitJBTable,TableColumnWidths,SimpleDialog}`、`util.meta.consts.MetaDataType`、`util.idea.LogUtil` | 项目内既有 | 表格列宽、对话框、常量、日志 | 否 |

**明确禁用**：任何 2021.2 之后的 IDEA API；`setShowIndentGuides`（不存在）、`setMinProportion`/`setHonorComponentsMinimumSize`（212 不确定）；对非物理 PSI 调 `buildInitialFoldings`；任何 `com.air.nc5dev.editor.bmf.*` import；`BmfValidationUtil`；Java 12+ 语法；Eclipse GEF/SWT 任何类；新增 `<depends>` / `<action>` / 改 `<idea-version>` / 加 until-build。

---

## 7. 共享知识（工程师逐条遵守）
1. **ID 生成**：`UUID.randomUUID().toString()`（小写连字符）；唯一性检查覆盖全部 `id` 属性及引用属性 `componentID`/`opItfID`/`ownerElementID`/`operationID`/`source`/`target`/`realsource`/`realtarget`/`refId`。**parameter 永远不生成、不写入 id**；归属靠 operationID，定位排序靠 name + sequence。
2. **未知内容保留**：dom4j Document 是唯一真相源；禁止并行 POJO 树；禁止对未知 section `clearContent()`；`BpfNodeFactory.wrap()` 对不认识标签一律返回 `BpfGenericNode`；`restore()` 保持 root 身份、只替换属性与子节点 → **所有 UI 必须按 BpfRef 重建，不得缓存 Element 引用跨 restore 使用**。
3. **属性读写**：`BpfAttrs.get()` 大小写不敏感 + trim；`raw()` 不 trim；`set()` 写回**原属性名**（versiontype 保持 versiontype），新属性用规范 camelCase；**值未变返回 false 且不触碰该属性**（保证 `logtype="ADD       "`、`visibility="PUBLIC"` 不被改写）。枚举归一返回 `null` 表示未知值 → 检查器只读原文，绝不改写。
4. **XML 序列化与格式保持（三级策略，硬要求）**：
   - Level-0：`dirty` 为空 → 直接返回 `BpfSourceImage.raw` 原文，**打开/关闭/切换页签绝不重排文件**。
   - Level-1（默认）：解析时 `BpfXmlFragmentIndex` 按先序记录每 Element 的「原文片段 + 原属性顺序」；`render()` 时**未改动子树（含前导空白文本）整段复用原文**，只对 dirty 元素及其祖先标签按画像重新序列化；新属性追加末尾。
   - Level-2：扫描器对齐失败时按画像全量重排 —— 原样输出 declaration、按 lineBreaksBetweenTags 决定是否换行、用 eol 与 indent，紧凑文件不加换行。**最低保证：编码/BOM/XML 声明/EOL/缩进风格、未知节点/属性/文本/注释/命名空间/空元素 100% 不丢。**
   - `asXML()` **只允许**用于 canonical 语义比较（脏判定/baseline/撤销快照/校验）；**绝不用于写盘字节、绝不用于 XML 视图显示**。`BpfXmlWriter.render()` 是唯一产出器（所见即所存）。
   - 写盘字节 = `BpfSourceImage.encode(text)` = BOM + `text.getBytes(image.charset)`；`file.setBinaryContent(bytes)` 在 `WriteCommandAction` 内完成。
5. **脏标记与 baseline**：`canonical()` = `asXML()` 归一文本；`isModified() = modified || session.viewDraft()!=null || workspace.isEditing()`；`draftChangedSinceBaseline()` 比较 canonical 兜底。baseline 只在**加载完成**与**保存成功**后设置。保存用 `AtomicBoolean saving` 防重入；成功后 `setModified(false)` + `setBaseline()` + `fireXmlReloaded()` → 第二次 Ctrl+S 提前返回 → **version 不重复递增**。
6. **selection key**：两套互不混用。`BpfRef`（UI 稳定视图 key）= `kind + ":" + (id 或 "row@"+rowToken) + "@" + ownerId`；rowToken 由 `AtomicLong` + `IdentityHashMap<Element,Long>` 分配，同 DOM 生命周期内稳定；restore 后按「先 id，后 ownerId+name+sequence」重建。`BpfSelectionCodec`（双向定位 key）= 有 id 元素 `"id:"+id`；parameter 用 `"path:"+operationId+"/"+name+"#"+sequence`。相等判断去重破回环。
7. **线程模型**：EDT 负责一切 Swing/PSI/Document/MarkupModel；`Task.Backgroundable` 只做读 bytes + 编码识别 + 解析 + 构造模型，不碰 UI；所有 `onSuccess/onThrowable/onCancel/onFinished`、`invokeLater`、`Timer`、`focusLost` 回调**第一句**必须 `disposed || BpfProjectGuard.isClosingOrDisposed(project)` 守卫；每次 `commitDocument` 前后各检查一次 `isUsable()` 与 `project.isDisposed()` 并 `try/catch(Throwable)`；写盘在 EDT 的 `WriteCommandAction` 内且内部二次 `checkUnchanged()`。
8. **dispose 生命周期**：`BpfFileEditor.dispose()` 置 disposed → cancel indicator → `unregisterWorkspace()` → `workspace.dispose()`；`BpfXmlViewFileEditor.dispose()` 停 Timer、移除全部监听、`releaseFoldings`、`releaseEditor`；`projectClosing` 只 `markClosing()`，**项目关闭期间绝不写文件、绝不 commitDocument**；`beforeFileClosed` 用户选「返回画板」时抛 `ProcessCanceledException` 保留草稿。
9. **命名与包约定**：`com.air.nc5dev.editor.bpf.*`；通用工具 `editor.common.*`（类名 `Bpf` 前缀）；P1 接口 `bpf/ext/`；类一律 `final`（除预留扩展的接口/基类）；不用 Lombok；公共签名写显式类型；**所有 Swing/UI 对象在构造函数或方法体内 new，字段声明不带初始化器（JRebel）**；`DialogWrapper` 在方法体内 `init()`。
10. **P0/P1 边界**：`BpfExtensionPoints` 只放接口与默认空注册表；P0 代码零 P1 实现引用；`BpfFieldCatalog.registerExtraSpecs()` 留扩展口。
11. **Java 11 上限**：可用 `var`、`List.of`、`Objects.equals`；禁 `record`、`sealed`、switch 箭头、文本块。
12. **`.bmf` 零影响**：`accept()`/`UnsavedTabTitle`/`UnsavedCloseGuard` 全部只判 `"bpf"`，不硬编码 `.bmf`；`ManualSave` 必须跳过非 BPF 选中编辑器；plugin.xml 只追加不重排。

---

## 8. 待明确事项（用户拍板 / 实机确认）
| # | 事项 | 建议默认 | 谁拍板 |
|---|---|---|---|
| 1 | 样例文件 | **已解决：本机存在 1241 个，见第 0 节确切路径**；工程师实机前对 `BpfXmlSupport`+`BpfXmlWriter` 跑解析→render→再解析往返回归 | 无需 |
| 2 | `JBSplitter.setMinProportion` | **已关闭**：源码判定避开，用 minimumSize + `"proportion"` 监听 + componentResized 兜底 | 已关闭 |
| 3 | PSI 折叠 API | 5 参 `createFileFromText(...,true)`、`setFoldingOutlineShown(true)`、`setIndentGuidesShown(true)` 已由 BMF 源码确认 212 可用；需用户在 2026 实机确认；失效则降级「裸 Document + 语法高亮、折叠关闭」 | 用户实机 |
| 4 | 编码写回 | 默认声明 encoding → BOM → file.getCharset() → UTF-8；**保存原样写回，绝不转 UTF-8**（BMF 强制 UTF-8 不跟随）；是否允许 GBK 原样写回 | 用户 |
| 5 | 格式保持严格度 | 默认 Level-1 原文片段复用；代价高可退 Level-2 全量重排（属性换行/缩进被重排可接受否） | 用户 |
| 6 | 校验错误是否阻断保存 | 默认非模态框，用户可强制保存（对齐官方「模型文件有错误，是否还要保存？」） | 用户 |
| 7 | 删除被引用方法/接口 | 默认影响分析清单，确认后「只摘除 refoperation/连线，保留目标节点」 | 用户 |
| 8 | .bpf 右键菜单入口 | 本设计不新增 `<action>`（避免动 `<actions>` 块）；需要则属 P1 | 用户 |
| 9 | BpfFileType 图标 | 默认 `AllIcons.FileTypes.Xml`（不得引用 BmfMDPIcons.FILE） | 用户 |
| 10 | until-build | 保持无 until-build | 用户 |
| 11 | busiactivity/opImpllist/rulers | P0 按未知节点只读保留在 DOM，P1 再编辑 | 用户 |
| 12 | plugin.xml 并行合并 | 另一条任务只改 BmfCanvasPanel.java、不动 plugin.xml；本设计 3 处追加。合并时确认追加位置未被占用 | team-lead |

---

## 9. PRD 需求池索引（实现验收对照）
P0-01 注册 / 02 解析草稿 / 03 画布 / 04 几何编辑 / 05 属性检查器 / 06 业务操作 CRUD / 07 接口 CRUD / 08 方法管理 / 09 参数管理 / 10 操作—方法关联 / 11 基础校验 / 12 保存与 version / 13 保存并发保护 / 14 独立 XML 视图 / 15 变更高亮与状态栏 / 16 未保存守卫 / 17 撤销重做 / 18 异常降级。
P1：Palette、dependConnection 连线、Reference 只读、新建向导、跨文件引用校验、类型选择器、布局辅助、搜索大纲、opImpllist 编辑、BMF 联动跳转。
P2：Java 代码生成、发布、数据库对比、BusiActivity、批量重构。

**关键业务规则**：草稿与磁盘分离；未知标签/属性/空元素/注释/文本/命名空间必须保留；保存保留原编码/BOM/声明/换行与缩进风格；UUID 小写连字符且文档内唯一；parameter 不生成 id；删除被引用方法/接口时影响分析；枚举读取 trim+大小写兼容、未知值只读保留；XML 视图应用前先结束单元格编辑并保留选中 id；不编译由用户自验。

---

# 附录 A · 设计变更单 A1（架构师高见远，已整合定稿）

> **本附录是对正文的修订与补充；凡与正文冲突处，以本附录为准。** 正文 §0 已包含主理人复核的 3 条事实修正（样例存在、proportion、plugin.xml 实际位置），此处不再重复。
> 状态：A1 已实机复核 `BmfCanvasPanel.java` 当前工作副本后出具；任务 #4 保持 completed。

## A1-1【阻断级修正】JBSplitter 监听属性名 `dividerLocation` → `proportion`

原设计 §0 第 5 条引用的是**修复前**的 BMF 源码，现已修正。当前工作副本 `BmfCanvasPanel.java` 实况：
- 第 583 行注释：「统一用 minimumSize + **proportion 属性**监听兜底」；
- 第 3503-3506 行：
```java
// JBSplitter 的父类 Splitter 只 fire "proportion"；"dividerLocation" 属于 JSplitPane，
// 写错会导致拖拽约束与比例缓存失效。
splitter.addPropertyChangeListener("proportion",
        event -> updateSplitterProportion(splitter, min, max, onProportion));
```
- `updateSplitterProportion` 用 `getProportion()` 读、`setProportion(clamped)` 同步钳制，用 `applyingLayout` 防回触发递归、`layoutDisposed` 防销毁后回调。

**正文需按以下 4 处替换**（连同发给工程师落地清单第 4 条共 5 处）：

| 位置 | 旧文本 | 新文本 |
|---|---|---|
| §0 第 5 条 | 「…统一用 minimumSize + dividerLocation 监听兜底」；`installSplitterConstraints()` 用 `addPropertyChangeListener("dividerLocation", …)` | 「…统一用 minimumSize + **proportion 属性**监听兜底」；`installSplitterConstraints()` 用 `addPropertyChangeListener("proportion", …)` + `ComponentListener.componentResized`，并在 `updateSplitterProportion` 里用 `getProportion()/setProportion()` 同步钳制 |
| §2 文件 #10 `../common/BpfSwing.java` | 「（含 dividerLocation 兜底）」 | 「（含 **proportion 属性 + componentResized 兜底与 applyingLayout 递归保护**）」 |
| §5 T04「具体做什么」 | 「用 `minimumSize` + `dividerLocation` 监听兜底」 | 「用 `minimumSize` + `"proportion"` 属性监听 + `componentResized` 兜底」 |
| §8 待明确事项 #2 | 「改用 `minimumSize` + `dividerLocation` 监听」 | 「改用 `minimumSize` + `"proportion"` 属性监听」 |

**新增共享知识第 13 条**：
> `JBSplitter` 约束统一封装在 `BpfSwing.installSplitterConstraints(JBSplitter, float min, float max, Consumer<Float>)`：监听 **`"proportion"`**（`"dividerLocation"` 属 `JSplitPane`，`JBSplitter` 父类 `Splitter` 不 fire，写错会导致拖拽约束与比例缓存失效）+ `ComponentListener.componentResized`；`updateSplitterProportion` 用 `getProportion()` 读、`setProportion(clamped)` 写，`Float.isFinite` 与 `0<current<=1` 校验，并用 `volatile boolean applyingLayout` + `layoutDisposed` 防 `setProportion` 回触发递归、防销毁后回调；`dispose()` 时置 `layoutDisposed=true`。**禁止调用 `setMinProportion` / `setHonorComponentsMinimumSize`。**
>
> 建议（QA 非阻断加固，工程师可顺手采纳）：同步 clamp 的 `finally` 用 `boolean previous = applyingLayout; ... finally { applyingLayout = previous; }` 而非无条件 `= false`，防御未来重构引入嵌套调用。

§3 类图、§6 依赖包、§9 依赖图不受影响；§8 #2「已关闭」结论不变。

## A1-2【确认已纳入并补强】引用关联与只读兼容 5 条规则

逐条核对，全部已在正文中，此处补强两处措辞：
1. `refoperation/@id = operation/@id` → §3.1 `link(bo, op)` 明确生成 `id="<op.id>"`；§7 #1；§5 T02 完成判据。✅
2. `opItfID → opinterface/@id`、`ownerElementID → busioperation/@id` → §3.1 `link()` 四属性（`id/opItfID/ownerElementID/componentID`）完整写出；§5 T02。✅
3. 样例问题 → **以正文 §0 第 1 条为准**：本机确有 1241 个样例，路径已给出；§8 #1 不再是阻断项，工程师应直接用真实样例校准格式画像与字段表。
4. `parameter` 无 id，靠 `operationID + name/sequence` → §7 #1「永远不生成、不写入 `id`」；§3.1 `BpfParameter` 不提供 `id()`、`BpfRef` 用 `rowToken`；§5 T04 完成判据。✅
5. `Reference` / `dependConnection` 存在、`busiactivity` 未出现、`Reference` 需 P1 只读兼容不能丢 → **追加到 §7 第 2 条（原文补充）**：
> - `celllist/Reference` 与 `connectlist/dependConnection` 属**已知但 P0 不编辑**结构：`BpfNodeFactory.wrap()` 对 `Reference` 返回 `BpfGenericNode`（P1 由 `BpfExtensionPoints.ReferenceView` 只读展示），对 `dependConnection` 返回 `BpfDependConnection` 只读包装；**二者及其全部属性/子元素/文本/注释必须由 `BpfXmlWriter` Level-1 原文片段复用完整保留，任何 CRUD 不得删除或重建 `celllist`/`connectlist` 整节，也不得清空 `refdepends`/`refdependLoseIDs`/`cellRemoveLog`/`rulers`**。`Reference` 的 `mdFilePath/moduleName/refId`、`dependConnection` 的 `source/realsource/target/realtarget/points` 一律只读保留。
> - **`busiactivity` 在 40 个样例中未出现 → P0 不得把它当已知标签、不得生成该节点、不得为其写字段目录**；万一出现按 `BpfGenericNode` 未知节点处理（与 P2 的 BusiActivity 编辑严格区分）。
> - `BpfOutline` 可选增加「引用（只读）」分组展示 `Reference`/`dependConnection`，但不得提供编辑入口；此项非 P0 硬性要求。

## A1-3【确认已纳入并强化】保存阶段 4 状态机与编码保留

原设计已覆盖：§0 第 1 条（BMF 在 clone 上 version+1、成功后回填，且明确标注「BMF 强制 UTF-8 读写的做法 BPF 不得跟随」）、§4 时序图③、§5 T03、§7 #4/#5（`asXML()` 只用于语义比较、`BpfXmlWriter` 唯一文本产出器、`BpfSourceImage.encode()` = BOM + `text.getBytes(image.charset)`）。

**强化为显式 4 阶段状态机**（追加到 §5 T03「具体做什么」第 6 点，并新增共享知识第 14 条）：
> `BpfSaveService` 定义 `BpfSavePhase{PREPARE, VALIDATE, COMMIT, NORMALIZE}`，逐阶段不变量：
> 1. **PREPARE**：`AtomicBoolean saving` CAS 防重入 → `workspace.commitCell()` → `session.applyPendingXml()` → `modified || draftChangedSinceBaseline()` 脏判定 → `checkUnchanged()`（disposed / 只读 / `snapshot` 与磁盘不一致 / 文本编辑器有未保存 document / XML 视图有未应用修改 → 直接返回）。**此阶段不计算 version**。
> 2. **VALIDATE**：**仅在 `(Document) xml.clone()` 候选副本上** `version+1` → `BpfXmlWriter.render(candidate, image, dirty)` → `BpfValidator.validateCandidate(xml)` → `BpfSaveValidationDialog.confirm()`。**活草稿的 `component.version` 与 DOM 全程不变**；CANCEL / 异常 / 校验失败一律退出，不进入 COMMIT。
> 3. **COMMIT**：`WriteCommandAction.runWriteCommandAction(project, …)` 内二次 `checkUnchanged()` + 再比对 `validatedDraft` 与 `session.viewDraft()`，然后 `file.setBinaryContent(BOM + text.getBytes(image.charset))`。**任何 IOException 退出且不进入 NORMALIZE**。
> 4. **NORMALIZE（仅写盘成功后）**：回填活草稿 version → 更新 `snapshot` → `BpfDocument.markSaved()` → `setModified(false)` → `session.setBaseline(canonical)` → `fireXmlReloaded()` → `BpfUndoManager.setBaseline()` → `saving=false`。
>
> **不变量**：version 只在 PREPARE 通过后于候选副本生成、只在 NORMALIZE 写入活草稿；取消/失败/并发冲突路径上活草稿 version 与 DOM 字节级不变；第二次 Ctrl+S 因 `modified=false` 且 canonical == baseline 在 PREPARE 提前返回，绝不重复递增。**明确不采用** BMF 的 `new String(bytes, UTF_8)` 读取与 `candidate.asXML().getBytes(UTF_8)` 全量写盘，原编码/BOM/XML 声明/EOL/缩进风格/未知 XML 内容由 `BpfSourceImage` + `BpfXmlWriter` 三级策略保证（Level-0 无改动逐字节返回原文、Level-1 未改动子树原文复用、Level-2 画像兜底重排）。

---

**定稿说明**：本文件 = 原系统设计全文（§0–§9）+ 设计变更单 A1（附录 A）+ 主理人 3 条事实修正（§0）。工程师任务 #5 以本文件为唯一实施依据，无需再向架构师索取。
