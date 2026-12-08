/*[- 数据导出用 INSERT。列顺序和方言字面量由导出策略确定，分隔符由调用方提供。
-]*/insert into [(${table})]([(${columns})]) values([(${values})])[(${separator})]