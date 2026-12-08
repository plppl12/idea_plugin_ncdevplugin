[# th:if="${kind == 'APP_CATEGORY'}"]
SELECT a.pk_appregister, a.pk_appregister, a.code, a.name, a.own_module, a.parent_id
FROM sm_appregister a
WHERE a.apptype = 0 AND COALESCE(a.dr, 0) = 0 AND a.own_module IS NOT NULL
ORDER BY a.code, a.name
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
