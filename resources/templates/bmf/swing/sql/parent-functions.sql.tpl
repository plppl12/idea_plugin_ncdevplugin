/*[- 选择 NC6 功能（功能编码、上级功能共用本 SQL，表 sm_funcregister）。
列序固定：1=cfunid、2=funcode、3=fun_name、4=parent_id（父功能主键）、5=p.funcode（父功能编码）。
功能编码参照用第 5 列按 funcode 组树，保证 key 仍是 funcode；上级功能参照用第 4 列按 cfunid 组树，key 仍是 cfunid。
NC6 顶层功能 parent_id 为 NULL 或 '~'，NULLIF 归一为 NULL 避免 '~' 占位节点。
注意：Java 侧已内嵌同版 SQL（PARENT_FUNCTIONS_SQL），本模板仅作对照维护，避免 classpath 旧模板导致列号不同步。
-]*/
SELECT f.cfunid, f.funcode, f.fun_name, NULLIF(f.parent_id, '~'), p.funcode
FROM sm_funcregister f
LEFT JOIN sm_funcregister p ON p.cfunid = NULLIF(f.parent_id, '~') AND COALESCE(p.dr, 0) = 0
WHERE COALESCE(f.dr, 0) = 0 AND (UPPER(f.funcode) LIKE ? OR UPPER(f.fun_name) LIKE ?)
ORDER BY f.funcode