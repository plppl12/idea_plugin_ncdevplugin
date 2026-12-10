/*[- 后端编辑后规则扩展点，首次生成后由业务代码维护。
-]*/import [(${dtoClass})];

final class AfterEditRules {
    private AfterEditRules() {
    }

    // Add business rules by kind, request area and key. Return only changed cells.
    // Use changes.head for form values and changes.body for row changes by area.
    static void apply(String kind, [(${dtoName})] request, [(${dtoName})].Changes changes) {
    }
}
