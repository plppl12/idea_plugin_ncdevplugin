/*[- 在发布事务开始前，复制受影响表的列与数据。
-]*/CREATE TABLE [(${backup})] AS SELECT * FROM [(${table})]
