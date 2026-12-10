/*[- 前后端编辑事件 DTO。变更结果及嵌套模型均支持 Java 序列化。
-]*/package [(${packageName})];

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class [(${dtoName})] implements java.io.Serializable {

    private static final long serialVersionUID = 1L;
    public String pageCode;
    public String area;
    public String key;
    public Object value;
    public Object oldValue;
    public Integer index;
    public List<Map<String, Object>> changedRows;
    public Map<String, Object> record;
    public Map<String, Object> card;
    public Map<String, Object> grid;

    public static final class Changes implements java.io.Serializable {

        private static final long serialVersionUID = 1L;
        public final Map<String, Area> head = new LinkedHashMap<>();
        public final Map<String, Area> body = new LinkedHashMap<>();
    }

    public static final class Area implements java.io.Serializable {

        private static final long serialVersionUID = 1L;
        public final List<Row> rows = new ArrayList<>();
    }

    public static final class Row implements java.io.Serializable {

        private static final long serialVersionUID = 1L;
        public String rowid;
        public final Map<String, Object> values = new LinkedHashMap<>();
    }
}
