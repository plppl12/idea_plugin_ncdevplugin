/*[- 查询参照代码定制官方发布记录，组件参数由 JDBC 绑定。
-]*/SELECT pk_config, code, name, ts FROM cfy_ref_config
WHERE componentid = ? AND COALESCE(dr, 0) = 0
UNION ALL
SELECT pk_history, NULL, NULL, ts FROM cfy_ref_history
WHERE componentid = ? AND COALESCE(dr, 0) = 0
ORDER BY 4 DESC
