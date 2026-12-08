package com.air.nc5dev.util.jdbc;

import com.air.nc5dev.util.idea.ProjectUtil;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.openapi.project.Project;

import java.io.IOException;
import java.util.List;

/**
 * <br>
 * <br>
 * <br>
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2022/8/3 0003 10:09
 * @project
 * @Version
 */
public class DatasourceConfigUtil {
    /**
     * 往IDEA的数据库database管理工具 新增数据连接
     *
     * @param project
     * @param basePath      项目ROOT文件夹路径
     * @param dataSourceVOS 数据源们
     * @return 本次新增的连接数
     */
    public static int addDatabaseToolLinks(Project project, String basePath, List<NCDataSourceVO> dataSourceVOS)
            throws IOException {
        if (dataSourceVOS == null || dataSourceVOS.isEmpty()) {
            return 0;
        }

        // 一次写完整个列表即可，不要按数据源个数重复解析/重复写同一个文件
        return ProjectUtil.addDatabaseToolLinks(project, basePath, dataSourceVOS);
    }
}
