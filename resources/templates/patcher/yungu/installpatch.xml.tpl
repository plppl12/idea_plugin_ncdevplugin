/*[- 云管家安装指令。为 replacement 目录下需要复制的目录生成对应的 copy 节点。
-]*/<?xml version="1.0" encoding="UTF-8"?>
<!-- 补丁名称：[(${name})] -->
<installpatch>
[# th:each="folder : ${folders}"]    <copy>
        <from>/replacement/[(${folder})]/</from>
        <to>/[(${folder})]/</to>
    </copy>
[/]</installpatch>
