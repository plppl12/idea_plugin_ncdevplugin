/*[- 数据导出时按主键删除原记录；复合主键条件以 AND 连接。
-]*/delete from [(${table})] where [# th:each="key : ${keys}"][(${key.name})]=[(${key.value})][# th:unless="${keyStat.last}"] and [/][/][(${separator})]