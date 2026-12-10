/*[- 解析事件 DTO 并执行后端规则，返回区域字段变更。
-]*/import com.alibaba.fastjson.JSON;
import [(${dtoClass})];
import nccloud.framework.web.container.IRequest;

final class AfterEditSupport {
    private AfterEditSupport() {
    }

    static [(${dtoName})].Changes handle(IRequest request, String kind) {
        [(${dtoName})] data = JSON.parseObject(request.read(), [(${dtoName})].class);
        if (data == null || data.key == null || data.area == null) {
            throw new IllegalArgumentException("缺少编辑后事件的区域或字段");
        }
        [(${dtoName})].Changes result = new [(${dtoName})].Changes();
        AfterEditRules.apply(kind, data, result);
        return result;
    }
}
