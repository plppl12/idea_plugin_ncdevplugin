/*[- 官方 java/client/Portalclass.ftl 的门户跳转类骨架。 -]*/package [(${packageName})];

import com.alibaba.fastjson.JSONObject;
import nc.vo.sscrp.rpbill.QryConditionVO;
import nccloud.pubitf.sscrp.rpbill.BasePortal;

/**
 * 门户类。
 * 对齐官方 BasePortal 的制单/展示跳转入口，页面 URL 由本应用编码推导，
 * 可在生成工程中按实际门户路由调整 PARAM_URL。
 */
public final class Portalclass extends BasePortal {

    @Override
    public JSONObject getURL4MakeBill(QryConditionVO param) {
        JSONObject paraData = new JSONObject();
        paraData.put("appcode", param.getAppcode());
        paraData.put("pagecode", param.getPagecode());
        paraData.put("status", "add");

        JSONObject result = new JSONObject();
        result.put(PARAM_URL, "/nccloud/[(${appCode})]");
        result.put(PARAM_DATA, paraData);
        return result;
    }

    @Override
    public JSONObject getURL4Show(QryConditionVO param) {
        JSONObject paraData = new JSONObject();
        paraData.put("appcode", param.getAppcode());
        paraData.put("pagecode", param.getPagecode());
        paraData.put("status", "browse");
        paraData.put("id", param.getBillid());

        JSONObject result = new JSONObject();
        result.put(PARAM_URL, "/nccloud/[(${appCode})]");
        result.put(PARAM_DATA, paraData);
        return result;
    }
}
