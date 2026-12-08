package com.air.nc5dev.util.exportpatcher.searchs;

import com.air.nc5dev.util.IoUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.vo.ExportConfigVO;
import com.air.nc5dev.vo.ExportContentVO;
import com.air.nc5dev.vo.FileContentVO;
import com.air.nc5dev.vo.ModuleWarpVO;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.roots.CompilerModuleExtension;
import lombok.Data;

import java.io.File;
import java.util.Iterator;
import java.util.Map;

/**
 * </br>
 * </br>
 * </br>
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2024/11/26 0026 19:28
 * @project
 * @Version
 */
@Data
public class NccloudHotwebsResourcesFileContentSearchImpl extends AbstractContentSearchImpl {
    @Override
    public void search(ExportContentVO contentVO) {
        if (contentVO.getHotwebsResourcePath() == null || contentVO.getHotwebsResourcePath().isBlank()) return;
        File dist = new File(new File(contentVO.getHotwebsResourcePath()), "dist");
        if (!dist.isDirectory()) {
            return;
        }

        if (dist.listFiles() == null || dist.listFiles().length < 1) {
            return;
        }

        if (!contentVO.isExportResources()
                || contentVO.indicator.isCanceled()) {
            return;
        }

        File resources = outputDirectory(contentVO);

        contentVO.indicator.setText("导出模块resources:" + resources.getPath());
        FileContentVO front = new FileContentVO()
                .setModule(null)
                .setFile(dist.getPath())
                .setFileTo(resources.getPath())
                .setHasChildDir(true)
                .setName(FileContentVO.NAME_MODULE_RESOURCES);
        if (!contentVO.isExportFrontSource()) {
            // 不导出前端源码时，跳过 __SOURCE__CODE__ 源码目录和 sourcemap 映射文件
            front.setFilter(NccloudHotwebsResourcesFileContentSearchImpl::keepWhenNoFrontSource);
        }
        contentVO.addOutFiles(front);
    }

    /**
     * 未勾选“导出前端源码”时，过滤掉前端源码类文件（__SOURCE__CODE__ 源码目录、*.js.map / *.css.map 映射文件），
     * 其余编译产物（*.js / *.css / 图片等）照常导出。
     *
     * @param file 前端 dist 里的文件
     * @return true 表示仍然导出
     */
    public static boolean keepWhenNoFrontSource(File file) {
        String path = file.getPath().replace('\\', '/').toLowerCase();
        if (path.contains("/__source__code__/") || path.endsWith("/__source__code__")) {
            return false;
        }

        String name = file.getName().toLowerCase();
        return !name.endsWith(".js.map") && !name.endsWith(".css.map");
    }

    public static File outputDirectory(ExportContentVO options) {
        // 预览和复制使用同一个前端部署目录，避免路径预测偏差。
        // Preview and copy share the frontend deployment directory so their paths agree.
        return new File(new File(options.getOutPath()).getParentFile(), "hotwebs/nccloud/resources");
    }
}
