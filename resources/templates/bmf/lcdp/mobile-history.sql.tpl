/*[- 查询移动代码定制官方发布记录，组件参数由 JDBC 绑定。
-]*/SELECT h.pk_history, COALESCE(a.code, h.pk_appregister), h.page_type, h.ts
FROM cfy_mobile_history h LEFT JOIN sm_appregister a ON a.pk_appregister = h.pk_appregister
WHERE h.componentid = ? AND COALESCE(h.dr, 0) = 0
ORDER BY h.ts DESC
