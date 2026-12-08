/*[- 官方元数据操作的标准 DML 导出脚本。语句由发布计划按目标方言渲染。
-]*/-- NC MDP 元数据操作 · [(${dialect})] 脚本模式

[# th:each="statement : ${statements}"][(${statement})];
[/]
COMMIT;
