/*[- 工具箱 DTO 文件，按选项生成包名和所需的导入。
-]*/[# th:if="${hasPackage}"]package [(${packageName})];

[/][# th:if="${lombok}"]import lombok.Data;
[/]import java.util.List;
[# th:if="${jsonField}"]import com.alibaba.fastjson.annotation.JSONField;
[/]
[(${source})]