/*[- 官方 MobileCreatorMainServiceImpl#generateSQL 的 dropTableSQLs 产物。
    建表与索引沿用 BmfDdlPlan.script()（01-schema.sql），这里只补删表脚本，默认不执行。 -]*/-- NC 元数据画板 · 移动端删表脚本（方言：[(${dialect})]）
-- 顺序与子表在后，避免外键约束冲突
[# th:each="table : ${tables}"]DROP TABLE [(${table})];
[/]
