/*[- 读取 NC6 组织类型字典（org_orgtype，官方 isbusinessunittype='Y' 或 isdepttype='Y'）。
列序：1=pk_orgtype（回写）、2=displayname、3=code，排序按官方 taborder。
两个 ? 为搜索框过滤占位符（编码/名称），与 Source.parameters()=2 对应。
-]*/SELECT pk_orgtype, displayname, code
FROM org_orgtype
WHERE COALESCE(dr, 0) = 0 AND (isbusinessunittype = 'Y' OR isdepttype = 'Y')
AND (UPPER(code) LIKE ? OR UPPER(displayname) LIKE ?)
ORDER BY taborder