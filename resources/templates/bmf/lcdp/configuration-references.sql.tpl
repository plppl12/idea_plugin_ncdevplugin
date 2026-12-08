[# th:if="${kind == 'APP_CATEGORY' || kind == 'MOBILE_APP_CATEGORY'}"]
/*[- 官方 AppclassTreeRef：dap_dapsystem 顶层/二级模块 + sm_appregister 应用分类。
     value 写回 code（不是 pk），parent_id 存的是父节点 code，故按 code 逐级还原层级。 -]*/
SELECT d.moduleid, d.moduleid, d.moduleid, COALESCE(d.systypename, d.systypecode), 'DAP', d.parentcode
FROM dap_dapsystem d
WHERE COALESCE(d.dr, 0) = 0 AND d.islightmodule = 'Y'
  AND (d.parentcode = '~' OR d.parentcode IS NULL
       OR (d.parentcode IN (SELECT t.moduleid FROM dap_dapsystem t
                            WHERE COALESCE(t.dr, 0) = 0 AND t.islightmodule = 'Y'
                              AND (t.parentcode = '~' OR t.parentcode IS NULL))
           [# th:if="${kind == 'MOBILE_APP_CATEGORY'}"]
           AND COALESCE(d.def1, ' ') = 'isMobile'
           [/]
           [# th:if="${kind == 'APP_CATEGORY'}"]
           AND COALESCE(d.def1, ' ') <> 'isMobile'
           [/]
       ))
UNION ALL
SELECT a.pk_appregister, a.code, a.code, a.name, COALESCE(a.own_module, ' '), a.parent_id
FROM sm_appregister a
WHERE a.apptype NOT IN (1, 2) AND COALESCE(a.dr, 0) = 0
  [# th:if="${kind == 'MOBILE_APP_CATEGORY'}"]
  /*[- 官方 mobile 分支只保留 isMobile 二级模块下的应用分类及其子分类。 -]*/
  AND (a.parent_id IN (SELECT m.moduleid FROM dap_dapsystem m
                       WHERE COALESCE(m.dr, 0) = 0 AND m.islightmodule = 'Y'
                         AND COALESCE(m.def1, ' ') = 'isMobile')
       OR a.parent_id IN (SELECT c.code FROM sm_appregister c
                          WHERE COALESCE(c.dr, 0) = 0 AND c.apptype NOT IN (1, 2)
                            AND c.parent_id IN (SELECT m.moduleid FROM dap_dapsystem m
                                                WHERE COALESCE(m.dr, 0) = 0 AND m.islightmodule = 'Y'
                                                  AND COALESCE(m.def1, ' ') = 'isMobile')))
  [/]
ORDER BY 3, 4
[/]
[# th:if="${kind == 'PARENT_MENU'}"]
SELECT m.pk_menuitem, m.menuitemcode, m.menuitemcode, m.menuitemname, m.pk_menu, m.parentcode
FROM sm_appmenuitem m
WHERE COALESCE(m.dr, 0) = 0 AND EXISTS (
    SELECT 1 FROM sm_appmenureg r WHERE r.pk_menu = m.pk_menu AND r.isdefault = 'Y' AND COALESCE(r.dr, 0) = 0
)
ORDER BY m.menuitemcode, m.menuitemname
[/]
[# th:if="${kind == 'USER_DEF_CATEGORY'}"]
SELECT r.pk_userdefrule, r.pk_userdefrule, r.code, r.name, NULL, NULL
FROM bd_userdefrule r
WHERE r.parent_id IS NULL AND COALESCE(r.dr, 0) = 0
ORDER BY r.code, r.name
[/]
[# th:if="${kind == 'PUBLISHED_APP'}"]
SELECT a.pk_appregister, a.code, a.code, a.name, a.own_module, a.parent_id
FROM sm_appregister a
WHERE a.apptype = 1 AND COALESCE(a.dr, 0) = 0 AND a.mdid = ?
ORDER BY a.code, a.name
[/]
[# th:if="${kind == 'ORG_TYPE'}"]
SELECT o.pk_orgtype, o.pk_orgtype, o.pk_orgtype, o.name, NULL, NULL
FROM org_orgtype o
WHERE COALESCE(o.dr, 0) = 0
ORDER BY o.name, o.pk_orgtype
[/]
