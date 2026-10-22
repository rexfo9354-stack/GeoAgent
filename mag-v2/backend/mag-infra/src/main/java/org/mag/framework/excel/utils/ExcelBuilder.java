package org.mag.framework.excel.utils;

import cn.hutool.poi.excel.ExcelUtil;
import cn.hutool.poi.excel.ExcelWriter;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.read.builder.ExcelReaderBuilder;
import org.apache.fesod.sheet.read.builder.ExcelReaderSheetBuilder;
import org.mag.framework.excel.annotation.FesodExcelProperty;
import org.mag.framework.excel.core.DefaultExcelListener;
import org.mag.framework.excel.core.ExcelListener;
import org.mag.framework.excel.core.ExcelResult;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Excel 导出构建器（对应旧系统 org.dromara.common.excel.utils.ExcelBuilder；
 * hutool-poi 实现 .xlsx 输出，列标题取自 FesodExcelProperty）。
 *
 * @author mag-v2
 */
public class ExcelBuilder<T> {

    private final Collection<T> data;
    private final Class<T> clazz;
    private String sheetName = "导出数据";

    private ExcelBuilder(Collection<T> data, Class<T> clazz) {
        this.data = data;
        this.clazz = clazz;
    }

    public static <T> ExcelBuilder<T> of(Collection<T> data, Class<T> clazz) {
        return new ExcelBuilder<>(data, clazz);
    }

    public ExcelBuilder<T> sheetName(String sheetName) {
        this.sheetName = sheetName;
        return this;
    }

    public void toResponse(HttpServletResponse response) {
        response.setCharacterEncoding("utf-8");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-disposition", "attachment;filename=export.xlsx");
        try (ExcelWriter writer = ExcelUtil.getWriter(true)) {
            writer.renameSheet(sheetName);
            List<String> headers = new ArrayList<>();
            List<Field> fields = new ArrayList<>();
            for (Field f : clazz.getDeclaredFields()) {
                FesodExcelProperty prop = f.getAnnotation(FesodExcelProperty.class);
                if (prop == null) {
                    continue;
                }
                headers.add(prop.value());
                fields.add(f);
            }
            writer.writeHeadRow(headers);
            if (data != null) {
                for (T row : data) {
                    List<Object> values = new ArrayList<>(fields.size());
                    for (Field f : fields) {
                        f.setAccessible(true);
                        try {
                            values.add(f.get(row));
                        } catch (Exception e) {
                            values.add(null);
                        }
                    }
                    writer.writeRow(values);
                }
            }
            writer.flush(response.getOutputStream(), true);
        } catch (IOException e) {
            throw new RuntimeException("导出失败", e);
        }
    }

    /**
     * 创建导入读取构造器（fesod 实现，对应旧系统 ExcelBuilder.read）。
     *
     * @param is    文件流
     * @param clazz 接收实体类
     * @return 导入读取构造器
     */
    public static <T> ReadBuilder<T> read(InputStream is, Class<T> clazz) {
        return new ReadBuilder<>(is, clazz);
    }

    /**
     * Excel 导入读取构造器。
     */
    public static final class ReadBuilder<T> {

        private final InputStream inputStream;

        private final Class<T> headType;

        private boolean validate = true;

        private ExcelListener<T> listener;

        private Integer sheetNo;

        private String sheetName;

        private ReadBuilder(InputStream inputStream, Class<T> headType) {
            this.inputStream = inputStream;
            this.headType = headType;
        }

        public ReadBuilder<T> validate(boolean validate) {
            this.validate = validate;
            return this;
        }

        public ReadBuilder<T> listener(ExcelListener<T> listener) {
            this.listener = listener;
            return this;
        }

        public ReadBuilder<T> sheetNo(Integer sheetNo) {
            this.sheetNo = sheetNo;
            return this;
        }

        public ReadBuilder<T> sheetName(String sheetName) {
            this.sheetName = sheetName;
            return this;
        }

        public List<T> doReadSync() {
            return createSheetBuilder(createReaderBuilder(null)).doReadSync();
        }

        public ExcelResult<T> doRead() {
            ExcelListener<T> readListener = listener;
            if (readListener == null) {
                readListener = new DefaultExcelListener<>(validate);
            }
            createSheetBuilder(createReaderBuilder(readListener)).doRead();
            return readListener.getExcelResult();
        }

        private ExcelReaderBuilder createReaderBuilder(ExcelListener<T> readListener) {
            ExcelReaderBuilder builder = FesodSheet.read(inputStream)
                .head(headType)
                .autoCloseStream(false);
            if (readListener != null) {
                builder.registerReadListener(readListener);
            }
            return builder;
        }

        private ExcelReaderSheetBuilder createSheetBuilder(ExcelReaderBuilder builder) {
            if (sheetNo != null && sheetName != null && !sheetName.isEmpty()) {
                return builder.sheet(sheetNo, sheetName);
            } else if (sheetNo != null) {
                return builder.sheet(sheetNo);
            } else if (sheetName != null && !sheetName.isEmpty()) {
                return builder.sheet(sheetName);
            }
            return builder.sheet();
        }
    }
}