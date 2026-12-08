package com.air.nc5dev.util;

import cn.hutool.core.util.StrUtil;
import com.air.nc5dev.enums.NcVersionEnum;
import com.air.nc5dev.editor.database.DatabaseDialect;
import com.air.nc5dev.util.template.CodeTemplates;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.dom4j.DocumentException;
import org.dom4j.Element;
import org.dom4j.io.OutputFormat;
import org.dom4j.io.XMLWriter;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UnsupportedEncodingException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.Set;
import java.util.UUID;

/**
 * thx
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class BmfUtil {
    String template;
    @Builder.Default
    private DatabaseDialect dialect = DatabaseDialect.ORACLE;
    private String billtype;
    private String billname;
    private String modulecode;
    String langcode;
    private String outfilepath;
    @Builder.Default
    private int defnum = 50;
    // 0 一主一子， 1 树卡, 2 LFW单据, 3 单子表 ，  4 单表，
    @Builder.Default
    int type = 0;
    String defName;
    NcVersionEnum versionEnum;

    /**
     * String 转 XML
     *
     * @param xmlStr
     * @return thx
     * 2013-3-4
     */
    public static org.dom4j.Document str2Xml(String xmlStr) {// Str是传入的一段XML内容的字符串
        org.dom4j.Document document = null;
        try {
            byte[] b = xmlStr.getBytes("UTF-8");
            if (b != null && b.length > 0 && b[0] < 0) {
                //>>>>>>>>>>>>>>该文件保存格式带BOM信息,所以截取掉前3个头信息<<<<<<<<<<<<<<<<
                xmlStr = new String(b, 3, b.length - 3, "UTF-8");
            }

        } catch (UnsupportedEncodingException e1) {
            e1.printStackTrace();
        }

        try {
            document = org.dom4j.DocumentHelper.parseText(xmlStr);// DocumentHelper.parseText(str)
            // 这个方法将传入的XML字符串转换处理后返回一个Document对象
            document.setXMLEncoding("utf-8");
        } catch (DocumentException e) {
            //System.out.println("可能是因为被复制的bmf文件,保存格式是UTF-8+BOM, 用EditPlus,另存为 UTF-8.");
            e.printStackTrace();
        }
        return document;
    }

    /**
     * XML 转 字符串
     *
     * @param document
     * @return thx
     * 2013-3-4
     */
    public String xml2Str(org.dom4j.Document document) {
        String XMLStr = document.asXML();// obj.asXML()则为Document对象转换为字符串方法
        return XMLStr;
    }

    /**
     * 生成文件
     *
     * @param document
     * @param outpath  2013-8-12
     * @author thx
     * @email t@holdhe.com
     */
    public static void writFile(org.dom4j.Document document, String outpath) {
        /*保存文档*/
        //System.out.println("保存文件到:"+outpath);
        outpath = outpath.replace("\\", "/");
        String dir = outpath.substring(0, outpath.lastIndexOf("/"));
        OutputFormat format = OutputFormat.createPrettyPrint();//设置美化格式
        format.setEncoding("UTF-8");//设置字符编码
        try {
            if (!deleteFile(outpath)) {
                creatdir(dir);
            }
            FileOutputStream out = new FileOutputStream(outpath);
            XMLWriter writer = new XMLWriter(out, format);
            writer.write(document);//输出XML文档
            writer.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static String writ2Str(org.dom4j.Document document) {
        OutputFormat format = OutputFormat.createPrettyPrint();//设置美化格式
        format.setEncoding("UTF-8");//设置字符编码
        String xml = null;
        StringWriter stringWriter = null;
        XMLWriter writer = null;
        try {
            stringWriter = new StringWriter(5000);
            writer = new XMLWriter(stringWriter, format);
            writer.write(document);//输出XML文档
            writer.close();
            xml = stringWriter.toString();
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            try {
                writer.close();
            } catch (Exception e) {
            }
        }

        return xml;
    }

    /**
     * 是否存在文件夹
     *
     * @param path 2013-8-12
     * @author thx
     * @email t@holdhe.com
     */
    public boolean isExist(String path) {
        //System.out.println("判断文件夹是否存在");
        File file = new File(path);
        // 判断文件夹是否存在,如果不存在则创建文件夹
        if (!file.exists()) {
            return false;
        }
        return true;
    }

    /**
     * 判断文件夹是否存在,没有则创建文件夹!
     *
     * @param path 2013-8-12
     * @author thx
     * @email t@holdhe.com
     */
    public static void creatdir(String path) {
        //System.out.println("判断文件夹是否存在,没有则创建文件夹!");
        File file = new File(path);
        // 判断文件夹是否存在,如果不存在则创建文件夹
        if (!file.exists()) {
            file.mkdir();
        }
    }

    /**
     * 删除文件,有文件且删除返回true,其他false
     *
     * @param sPath 2013-8-12
     * @author thx
     * @email t@holdhe.com
     */
    public static boolean deleteFile(String sPath) {
        //System.out.println("删除文件!");
        boolean flag = false;
        File file = new File(sPath);
        // 路径为文件且不为空则进行删除
        if (file.isFile() && file.exists()) {

            file.delete();
            flag = true;
            //System.out.println("删除已存在文件 "+sPath);
        }
        return flag;
    }

    /**
     * 完完整整复制文件,用于备份
     *
     * @param inpath
     * @param outpath 2013-8-11
     * @throws IOException
     * @author thx
     * @email t@holdhe.com
     */
    public static void copyfile(String inpath, String outpath) throws IOException {
        //System.out.println("复制文件"+inpath+"到"+outpath);
        BufferedInputStream inBuff = null;
        BufferedOutputStream outBuff = null;
        try {
            // 新建文件输入流并对它进行缓冲
            inBuff = new BufferedInputStream(new FileInputStream(inpath));
            // 新建文件输出流并对它进行缓冲
            outBuff = new BufferedOutputStream(new FileOutputStream(outpath));
            // 缓冲数组
            byte[] b = new byte[1024 * 5];
            int len;
            while ((len = inBuff.read(b)) != -1) {
                outBuff.write(b, 0, len);
            }
            // 刷新此缓冲的输出流
            outBuff.flush();
        } finally {
            // 关闭流
            if (inBuff != null)
                inBuff.close();
            if (outBuff != null)
                outBuff.close();
        }
    }

    /**
     * inpath 绝对路径下的bmf 生成新bmf文件到指定outpath绝对路径位置,
     *
     * @param inpath
     * @param outpath 2013-8-11
     * @throws IOException
     * @author thx
     * @email t@holdhe.com
     */
    public void newbmf() throws IOException {
        String rootId = UUID.randomUUID().toString();
        String module = modulecode.toLowerCase(Locale.ROOT);
        String billCodeLower = billtype.toLowerCase(Locale.ROOT);
        String billClass = billtype.substring(0, 1).toUpperCase(Locale.ROOT) + billCodeLower.substring(1);
        org.dom4j.Document doc = parseGeneratedXml(CodeTemplates.render(template, Map.of(
                "rootId", rootId, "billCode", CodeTemplates.xml(billtype),
                "billCodeUpper", CodeTemplates.xml(billtype.toUpperCase(Locale.ROOT)),
                "billCodeLower", CodeTemplates.xml(billCodeLower), "billClass", CodeTemplates.xml(billClass),
                "billName", CodeTemplates.xml(billname), "module", CodeTemplates.xml(module))));
        Element root = doc.getRootElement();

        HashMap<String, String> replateMap = new HashMap<>(100);
        UUID uuid;
        replateMap.put(root.attributeValue("id"), rootId);

        String[] defNames = StringUtil.split(defName, ",");
        if (CollUtil.isEmpty(defNames)) {
            defNames = new String[]{"vdef"};
        }

        Element celllist = root.element("celllist");
        if (celllist != null) {
            List<Element> entityNodeList = celllist.elements("entity");
            if (CollUtil.isNotEmpty(entityNodeList)) {
                for (int i = 0; i < entityNodeList.size(); i++) {
                    Element entity = entityNodeList.get(i);
                    String entityIdOld = entity.attributeValue("id");
                    uuid = UUID.randomUUID();
                    replateMap.put(entityIdOld, uuid.toString());//替换实体ID

                    Element attributelist = entity.element("attributelist");
                    List<Element> attributeNodeList = attributelist.elements("attribute");
                    if (attributeNodeList != null && attributeNodeList.size() > 0) {
                        for (Element attribute : attributeNodeList) {
                            String attributeId = attribute.attributeValue("id");
                            uuid = UUID.randomUUID();
                            replateMap.put(attributeId, uuid.toString());//替换实体字段ID
                        }
                    }

                    addDefFieds(defNames, 0, i, entityIdOld, attributelist, attributeNodeList.size(), defnum,
                            replateMap);
                }
            }

            List<Element> Reference = celllist.elements("Reference");//实体与接口之间的映射关系
            if (Reference != null && Reference.size() > 0) {
                for (Element element : Reference) {
                    String ID = element.attributeValue("id");
                    uuid = UUID.randomUUID();
                    replateMap.put(ID, uuid.toString());//替换实体与接口之间的映射关系ID
                }
            }

            List<Element> Enumerate = celllist.elements("Enumerate");//枚举
            if (Enumerate != null && Enumerate.size() > 0) {
                for (Element en : Enumerate) {
                    String ID = en.attributeValue("id");
                    uuid = UUID.randomUUID();
                    replateMap.put(ID, uuid.toString());//替换枚举ID
                    Element attlist = en.element("enumitemlist");
                    List<Element> atts = attlist.elements("enumitem");
                    if (atts != null && atts.size() > 0) {
                        for (Element element : atts) {
                            ID = element.attributeValue("id");
                            uuid = UUID.randomUUID();
                            replateMap.put(ID, uuid.toString());//替换枚举字段ID
                        }
                    }
                }
            }

            List<Element> busiIterface = celllist.elements("busiIterface");//自定义接口
            if (busiIterface != null && busiIterface.size() > 0) {
                for (Element en : busiIterface) {
                    String ID = en.attributeValue("id");
                    uuid = UUID.randomUUID();
                    replateMap.put(ID, uuid.toString());//替换接口ID
                    Element attlist = en.element("busiItfAttrs");
                    List<Element> atts = attlist.elements("busiItAttr");
                    if (atts != null && atts.size() > 0) {
                        for (Element element : atts) {
                            ID = element.attributeValue("id");
                            uuid = UUID.randomUUID();
                            replateMap.put(ID, uuid.toString());//替换接口字段ID
                        }
                    }
                }
            }

            List<Element> notecell = celllist.elements("notecell");//注释
            if (notecell != null && notecell.size() > 0) {
                for (Element en : notecell) {
                    String ID = en.attributeValue("id");
                    uuid = UUID.randomUUID();
                    replateMap.put(ID, uuid.toString());//替换注释ID
                }
            }
        }

        //>>>>>>>>>>>>>>>>分割线,下面是root 下的另外一个节点集合<<<<<<<<<<<<<<<<<<
        Element connectlist = root.element("connectlist");//实体与其他接口,实体的关系集合
        if (connectlist != null) {
            List<Element> bus = connectlist.elements("busiitfconnection");//实体与接口的连接线
            if (bus != null && bus.size() > 0) {
                for (Element element : bus) {
                    String ID = element.attributeValue("id");
                    uuid = UUID.randomUUID();
                    replateMap.put(ID, uuid.toString());//替换实体与接口的连接线ID
                }
            }
            List<Element> Agg = connectlist.elements("AggregationRelation");//实体与实体的连接线
            if (Agg != null && Agg.size() > 0) {
                for (Element element : Agg) {
                    String ID = element.attributeValue("id");
                    uuid = UUID.randomUUID();
                    replateMap.put(ID, uuid.toString());//替换实体与实体的连接线ID
                }
            }

            List<Element> note = connectlist.elements("noteConnection");//实体与注释的连接线
            if (note != null && note.size() > 0) {
                for (Element element : note) {
                    String ID = element.attributeValue("id");
                    uuid = UUID.randomUUID();
                    replateMap.put(ID, uuid.toString());//替换实体与注释的连接线ID
                }
            }

        }

        String str = writ2Str(doc);

        Set<String> keys = replateMap.keySet();
        for (String key : keys) {
            str = StrUtil.replace(str, key, replateMap.get(key));
        }

        doc = parseGeneratedXml(str);
        // 目标文件已存在时明确报错，绝不静默覆盖用户已有的元数据文件。
        // Refuse to silently overwrite an existing metadata file.
        String outBmfPath = outfilepath + File.separatorChar + billtype + ".bmf";
        if (new File(outBmfPath).exists()) {
            throw new IOException("元数据文件已存在，未覆盖写入：" + outBmfPath
                    + "\n请修改单据编码或输出路径后重试。");
        }
        writFile(doc, outBmfPath);

        processTreeCard(module, billCodeLower, billClass);
    }

    private org.dom4j.Document parseGeneratedXml(String xml) throws IOException {
        try {
            return org.dom4j.DocumentHelper.parseText(xml);
        } catch (DocumentException error) {
            throw new IOException("生成的 BMF 无法解析：" + template, error);
        }
    }

    public static void addDefFieds(String[] defNames, int start, int entityIndex, String entityId,
                                   Element attributelist,
                                   int sequenceStart, int defnum, HashMap<String, String> replateMap) {
        String defPrefix = entityIndex >= defNames.length ? defNames[0] : defNames[entityIndex];
        //增加自定义项目！！！！！
        for (int x = 1; x <= defnum; x++) {
            Element def = attributelist.addElement("attribute");
            def.addAttribute("accessStrategy", "");
            def.addAttribute("accesspower", "false");
            def.addAttribute("accesspowergroup", "");
            def.addAttribute("calculation", "false");
            def.addAttribute("classID", entityId);
            def.addAttribute("createIndustry", "0");
            def.addAttribute("dataType", "BS000010000100001056");
            def.addAttribute("dataTypeStyle", "SINGLE");
            def.addAttribute("dbtype", "varchar");
            def.addAttribute("defaultValue", "");
            def.addAttribute("description", "");
            def.addAttribute("displayName", "自定义项" + (x + start));
            def.addAttribute("dynamic", "false");
            def.addAttribute("dynamicTable", "");
            def.addAttribute("fieldName", defPrefix + (x + start));
            def.addAttribute("fieldType", "varchar");
            def.addAttribute("fixedLength", "false");
            def.addAttribute("forLocale", "false");
            def.addAttribute("help", "");
            def.addAttribute("id", UUID.randomUUID().toString());
            def.addAttribute("industryChanged", "false");
            def.addAttribute("isActive", "true");
            def.addAttribute("isAuthorization", "true");
            def.addAttribute("isDefaultDimensionAttribute", "false");
            def.addAttribute("isDefaultMeasureAttribute", "false");
            def.addAttribute("isFeature", "false");
            def.addAttribute("isGlobalization", "false");
            def.addAttribute("isHide", "false");
            def.addAttribute("isKey", "false");
            def.addAttribute("isReadOnly", "false");
            def.addAttribute("isShare", "false");
            def.addAttribute("notSerialize", "false");
            def.addAttribute("isNullable", "true");
            def.addAttribute("isSource", "true");
            def.addAttribute("length", "101");
            def.addAttribute("maxValue", "");
            def.addAttribute("minValue", "");
            def.addAttribute("modifyIndustry", "0");
            def.addAttribute("name", defPrefix + (x + start));
            def.addAttribute("precise", "");
            def.addAttribute("refModelName", "");
            def.addAttribute("resid", "");
            def.addAttribute("sequence", "" + (sequenceStart + x + start));
            def.addAttribute("typeDisplayName", "自定义项");
            def.addAttribute("typeName", "CUSTOM");
            def.addAttribute("versionType", "0");
            def.addAttribute("visibility", "public");
        }
    }

    /** 新建/历史 BMF 字段节点缺失的官方默认属性：{属性名, 默认值}，仅补缺失或空值。 */
    private static final String[][] ATTRIBUTE_DEFAULTS = {
            {"accessStrategy", ""},
            {"accesspower", "false"},
            {"accesspowergroup", ""},
            {"calculation", "false"},
            {"defaultValue", ""},
            {"description", ""},
            {"dynamic", "false"},
            {"dynamicTable", ""},
            {"fixedLength", "false"},
            {"forLocale", "false"},
            {"help", ""},
            {"isAuthorization", "true"},
            {"isDefaultDimensionAttribute", "false"},
            {"isDefaultMeasureAttribute", "false"},
            {"isFeature", "false"},
            {"isGlobalization", "false"},
            {"isHide", "false"},
            {"isReadOnly", "false"},
            {"isShare", "false"},
            {"maxValue", ""},
            {"minValue", ""},
            {"notSerialize", "false"},
            {"precise", ""},
            {"refModelName", ""},
            {"resid", ""},
            // 标品字段的固定默认值，缺失的 versionType 会使 Oracle 拒绝发布。
            // These are standard field defaults. Oracle rejects publication when versionType is missing.
            {"createIndustry", "0"},
            {"modifyIndustry", "0"},
            {"industryChanged", "false"},
            {"isActive", "true"},
            {"isSource", "false"},
            {"versionType", "0"},
            {"visibility", "public"}
    };

    /**
     * 给新建的 BMF attribute 节点补齐官方/标品要求的默认属性；仅在属性缺失或值为空时补，不覆盖已有值。
     *
     * @param attribute 待补全的 attribute 节点，其它类型节点会被忽略
     */
    public static void fillAttributeDefaults(Element attribute) {
        if (attribute == null || !"attribute".equalsIgnoreCase(attribute.getName())) return;
        for (String[] entry : ATTRIBUTE_DEFAULTS) {
            String value = attribute.attributeValue(entry[0]);
            if (value == null || value.isBlank()) attribute.addAttribute(entry[0], entry[1]);
        }
    }

    /**
     * 树卡处理
     */
    private void processTreeCard(String module, String billCodeLower, String billClass) throws IOException {
        if (type != 1) {
            return;
        }
        Path directory = Path.of(outfilepath).toAbsolutePath();
        Path sqlPath = directory.resolveSibling(directory.getFileName() + ".sql");
        Path javaPath = directory.resolveSibling(billClass + "ClassRefModel.java");
        String referenceClass = "nc.ui." + module + ".ref." + billClass + "ClassRefModel";
        String refId = UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String sql = CodeTemplates.render("metadata/bmf/tree-card/register.sql", Map.of(
                "code", dialect.textLiteral(billtype + "01"), "module", dialect.textLiteral(module),
                "name", dialect.textLiteral(billname), "refId", dialect.textLiteral(refId),
                "referenceClass", dialect.textLiteral(referenceClass)));
        String java = CodeTemplates.render("metadata/bmf/tree-card/TreeCardRefModel.java", Map.of(
                "module", module, "billCodeLower", billCodeLower, "billClass", billClass));
        Files.writeString(sqlPath, sql);
        Files.writeString(javaPath, java);
    }
}
