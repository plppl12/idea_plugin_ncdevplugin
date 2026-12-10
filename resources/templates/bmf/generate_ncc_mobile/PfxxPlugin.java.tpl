package [(${package})];

/**
 * 外部交换平台（pluOutExchange）：对应 HOME 中 <主实体简名>PfxxPlugin 的插件类入口。
 * 需在 HOME 启用 1221 外部交换平台且存在 xx_busiprodef 表后，由平台脚本完成预置数据注册。
 */
public final class [(${appCode})]PfxxPlugin {
    public static final String BILL_TYPE = "[(${appCode})]";
    public static final String PLUGIN_CLASS = "[(${package})].[(${appCode})]PfxxPlugin";
}
