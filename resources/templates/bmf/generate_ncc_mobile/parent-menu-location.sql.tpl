SELECT m.pk_menu FROM sm_appmenuitem m
WHERE m.menuitemcode = [(${code})] AND COALESCE(m.dr, 0) = 0
AND (EXISTS (
    SELECT 1 FROM sm_appmenureg r WHERE r.pk_menu = m.pk_menu AND r.isdefault = 'Y' AND COALESCE(r.dr, 0) = 0
) OR NOT EXISTS (
    SELECT 1 FROM sm_appmenuitem p JOIN sm_appmenureg r ON r.pk_menu = p.pk_menu
    WHERE p.menuitemcode = m.menuitemcode AND COALESCE(p.dr, 0) = 0 AND r.isdefault = 'Y' AND COALESCE(r.dr, 0) = 0
))
