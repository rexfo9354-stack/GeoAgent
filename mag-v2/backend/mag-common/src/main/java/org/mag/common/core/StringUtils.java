package org.mag.common.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * 字符串工具（对应旧系统 org.dromara.common.core.utils.StringUtils 常用 API 子集，纯 JDK 实现）。
 *
 * @author mag-v2
 */
public class StringUtils {

    public static final String EMPTY = "";

    /**
     * 分隔符（对齐旧系统 StringUtils.SEPARATOR）
     */
    public static final String SEPARATOR = ",";

    /**
     * 冒号（对齐旧系统 StringUtils.COLON）
     */
    public static final String COLON = ":";

    /**
     * 斜杠（对齐旧系统 StringUtils.SLASH）
     */
    public static final String SLASH = "/";

    /**
     * 未找到索引（对齐 commons-lang3 StringUtils.INDEX_NOT_FOUND）
     */
    public static final int INDEX_NOT_FOUND = -1;

    protected StringUtils() {
    }

    public static boolean isBlank(String str) {
        return str == null || str.isBlank();
    }

    public static boolean isNotBlank(String str) {
        return !isBlank(str);
    }

    /**
     * 若字符串为 blank 则返回默认值（对齐旧系统 StringUtils.defaultIfBlank）
     */
    public static String defaultIfBlank(String str, String defaultStr) {
        return isBlank(str) ? defaultStr : str;
    }

    /**
     * 若字符串为 empty 则返回默认值（对齐旧系统 StringUtils.defaultIfEmpty）
     */
    public static String defaultIfEmpty(String str, String defaultStr) {
        return isEmpty(str) ? defaultStr : str;
    }

    public static boolean isEmpty(CharSequence cs) {
        return cs == null || cs.length() == 0;
    }

    public static boolean isNotEmpty(CharSequence cs) {
        return !isEmpty(cs);
    }

    public static boolean equals(String s1, String s2) {
        return s1 == null ? s2 == null : s1.equals(s2);
    }

    public static boolean equalsIgnoreCase(String s1, String s2) {
        return s1 == null ? s2 == null : s1.equalsIgnoreCase(s2);
    }

    public static boolean equalsAny(String str, String... values) {
        if (values == null) {
            return false;
        }
        for (String v : values) {
            if (equals(str, v)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 模板格式化（{} 占位，对应 hutool StrUtil.format 风格）。
     */
    public static String format(String template, Object... params) {
        if (isBlank(template) || params == null || params.length == 0) {
            return template;
        }
        try {
            return String.format(template.replace("{}", "%s"), params);
        } catch (Exception e) {
            return template;
        }
    }

    public static boolean contains(CharSequence str, CharSequence sub) {
        return str != null && sub != null && str.toString().contains(sub);
    }

    public static boolean containsIgnoreCase(CharSequence str, CharSequence sub) {
        if (str == null || sub == null) {
            return false;
        }
        return str.toString().toLowerCase().contains(sub.toString().toLowerCase());
    }

    public static boolean containsAny(String str, String... subs) {
        if (str == null || subs == null) {
            return false;
        }
        for (String sub : subs) {
            if (sub != null && str.contains(sub)) {
                return true;
            }
        }
        return false;
    }

    public static boolean startWith(CharSequence str, CharSequence prefix) {
        return str != null && prefix != null && str.toString().startsWith(prefix.toString());
    }

    public static boolean startWithIgnoreCase(CharSequence str, CharSequence prefix) {
        return str != null && prefix != null && str.toString().regionMatches(true, 0, prefix.toString(), 0, prefix.length());
    }

    public static boolean startWithAnyIgnoreCase(CharSequence str, CharSequence... prefixes) {
        if (str == null || prefixes == null) {
            return false;
        }
        for (CharSequence prefix : prefixes) {
            if (prefix != null && startWithIgnoreCase(str, prefix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断字符串是否为 http/https 链接（对齐旧系统 StringUtils.ishttp）。
     */
    public static boolean ishttp(String link) {
        return isNotBlank(link) && (startWithIgnoreCase(link, "http://") || startWithIgnoreCase(link, "https://"));
    }

    public static boolean endWith(CharSequence str, CharSequence suffix) {
        return str != null && suffix != null && str.toString().endsWith(suffix.toString());
    }

    public static String substringAfterLast(String str, String separator) {
        if (isBlank(str) || separator == null) {
            return str;
        }
        int idx = str.lastIndexOf(separator);
        return idx < 0 ? str : str.substring(idx + separator.length());
    }

    public static String substringBefore(String str, String separator) {
        if (isBlank(str) || separator == null) {
            return str;
        }
        int idx = str.indexOf(separator);
        return idx < 0 ? str : str.substring(0, idx);
    }

    public static String substringAfter(String str, String separator) {
        if (isBlank(str) || separator == null) {
            return str;
        }
        int idx = str.indexOf(separator);
        return idx < 0 ? str : str.substring(idx + separator.length());
    }

    public static String join(Iterable<?> iterable, String separator) {
        if (iterable == null) {
            return null;
        }
        String sep = separator == null ? EMPTY : separator;
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Object o : iterable) {
            if (!first) {
                sb.append(sep);
            }
            sb.append(o == null ? EMPTY : o);
            first = false;
        }
        return sb.toString();
    }

    public static String trim(String str) {
        return str == null ? null : str.trim();
    }

    /**
     * 转小写（对齐 commons-lang3 StringUtils.lowerCase）
     */
    public static String lowerCase(String str) {
        return str == null ? null : str.toLowerCase();
    }

    /**
     * 转大写（对齐 commons-lang3 StringUtils.upperCase）
     */
    public static String upperCase(String str) {
        return str == null ? null : str.toUpperCase();
    }

    public static String upperFirst(String str) {
        if (isBlank(str)) {
            return str;
        }
        return Character.toUpperCase(str.charAt(0)) + str.substring(1);
    }

    public static String lowerFirst(String str) {
        if (isBlank(str)) {
            return str;
        }
        return Character.toLowerCase(str.charAt(0)) + str.substring(1);
    }

    public static String capitalize(String str) {
        return upperFirst(str);
    }

    public static boolean isNumeric(String str) {
        if (isBlank(str)) {
            return false;
        }
        for (int i = 0; i < str.length(); i++) {
            if (!Character.isDigit(str.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    public static String[] split(String str, CharSequence separator) {
        if (str == null) {
            return null;
        }
        if (separator == null) {
            return new String[]{str};
        }
        return str.split(java.util.regex.Pattern.quote(separator.toString()));
    }

    public static String replace(String str, String search, String replacement) {
        if (str == null) {
            return null;
        }
        return str.replace(search, replacement);
    }

    /**
     * 依次对查找串进行替换（对齐旧系统 hutool StrUtil.replaceEach 的近义实现）。
     */
    public static String replaceEach(String text, String[] searchList, String[] replacementList) {
        if (text == null || searchList == null || searchList.length == 0) {
            return text;
        }
        StringBuilder sb = new StringBuilder(text);
        for (int i = 0; i < searchList.length; i++) {
            String search = searchList[i];
            if (search == null || search.isEmpty()) {
                continue;
            }
            String replacement = (replacementList != null && i < replacementList.length) ? replacementList[i] : null;
            int idx = sb.indexOf(search);
            while (idx >= 0) {
                if (replacement == null) {
                    sb.delete(idx, idx + search.length());
                } else {
                    sb.replace(idx, idx + search.length(), replacement);
                    idx = sb.indexOf(search, idx + replacement.length());
                }
                idx = replacement == null ? sb.indexOf(search, idx) : idx;
            }
        }
        return sb.toString();
    }

    /**
     * 字符串转 list（对齐旧系统 StringUtils.str2List）
     *
     * @param str         字符串
     * @param sep         分隔符（null 时用逗号）
     * @param filterBlank 过滤纯空白
     * @param trim        去掉首尾空白
     * @return list
     */
    public static List<String> str2List(String str, String sep, boolean filterBlank, boolean trim) {
        List<String> list = new ArrayList<>();
        if (isEmpty(str)) {
            return list;
        }
        if (filterBlank && isBlank(str)) {
            return list;
        }
        String separator = sep == null ? SEPARATOR : sep;
        for (String s : str.split(java.util.regex.Pattern.quote(separator))) {
            if (filterBlank && isBlank(s)) {
                continue;
            }
            if (trim) {
                s = s.trim();
            }
            list.add(s);
        }
        return list;
    }

    /**
     * 按逗号切分字符串（对齐旧系统 StringUtils.splitList）
     */
    public static List<String> splitList(String str) {
        return splitList(str, SEPARATOR);
    }

    /**
     * 按指定分隔符切分字符串
     */
    public static List<String> splitList(String str, String separator) {
        if (isBlank(str)) {
            return new ArrayList<>(0);
        }
        return str2List(str, separator, true, true);
    }

    /**
     * 以逗号拼接可迭代对象（对齐旧系统 StringUtils.joinComma）
     */
    public static String joinComma(Iterable<?> iterable) {
        return join(iterable, SEPARATOR);
    }

    /**
     * 以逗号拼接数组
     */
    public static String joinComma(Object[] array) {
        if (array == null) {
            return null;
        }
        return join(java.util.Arrays.asList(array), SEPARATOR);
    }

    /**
     * 忽略大小写判断字符串是否在指定列表中（对齐旧系统 StringUtils.equalsAnyIgnoreCase）
     */
    public static boolean equalsAnyIgnoreCase(CharSequence str, CharSequence... values) {
        if (str == null || values == null) {
            return false;
        }
        for (CharSequence v : values) {
            if (v != null && str.toString().equalsIgnoreCase(v.toString())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 切分字符串并转换元素类型（分隔符默认逗号，对齐旧系统 StringUtils.splitTo）
     */
    public static <T> List<T> splitTo(String str, Function<? super Object, T> mapper) {
        return splitTo(str, SEPARATOR, mapper);
    }

    /**
     * 切分字符串并转换元素类型（对齐旧系统 StringUtils.splitTo）
     */
    public static <T> List<T> splitTo(String str, String separator, Function<? super Object, T> mapper) {
        List<T> result = new ArrayList<>();
        if (isBlank(str)) {
            return result;
        }
        for (String s : str2List(str, separator, true, true)) {
            if (s == null) {
                continue;
            }
            T t = mapper.apply(s);
            if (t != null) {
                result.add(t);
            }
        }
        return result;
    }

    /**
     * 替换首个匹配（对齐 hutool StrUtil.replaceOnce）
     */
    public static String replaceOnce(String text, String search, String replacement) {
        if (text == null || search == null || search.isEmpty()) {
            return text;
        }
        int idx = text.indexOf(search);
        if (idx < 0) {
            return text;
        }
        return text.substring(0, idx) + (replacement == null ? EMPTY : replacement) + text.substring(idx + search.length());
    }

    /**
     * 若字符串为 blank 则返回默认值（对齐 hutool StrUtil.blankToDefault）
     */
    public static String blankToDefault(String str, String defaultValue) {
        return isBlank(str) ? defaultValue : str;
    }

    /**
     * 反转首字母为小写（对齐 hutool StrUtil.uncapitalize）
     */
    public static String uncapitalize(String str) {
        return lowerFirst(str);
    }

    /**
     * 截取字符串（对齐 hutool StrUtil.sub，支持负索引）
     *
     * @param str   字符串
     * @param start 开始位置
     * @return 结果
     */
    public static String substring(final String str, int start) {
        return substring(str, start, str == null ? 0 : str.length());
    }

    /**
     * 截取字符串（对齐 hutool StrUtil.sub，支持负索引）
     *
     * @param str   字符串
     * @param start 开始位置
     * @param end   结束位置
     * @return 结果
     */
    public static String substring(final String str, int start, int end) {
        if (str == null) {
            return null;
        }
        int len = str.length();
        if (end < 0) {
            end += len;
        }
        if (start < 0) {
            start += len;
        }
        if (end > len) {
            end = len;
        }
        if (start > end) {
            int tmp = start;
            start = end;
            end = tmp;
        }
        if (start < 0) {
            start = 0;
        }
        if (end < 0) {
            end = 0;
        }
        return str.substring(start, end);
    }

    /**
     * 截取两个标记之间的字符串（对齐 commons-lang3 StringUtils.substringBetween）
     */
    public static String substringBetween(String str, String open, String close) {
        if (str == null || open == null || close == null) {
            return null;
        }
        int start = str.indexOf(open);
        if (start < 0) {
            return null;
        }
        start += open.length();
        int end = str.indexOf(close, start);
        if (end < 0) {
            return null;
        }
        return str.substring(start, end);
    }

    /**
     * 返回指定字符序列首次出现的位置（对齐 commons-lang3 StringUtils.indexOf）
     */
    public static int indexOf(final CharSequence seq, final CharSequence searchSeq) {
        if (seq == null || searchSeq == null) {
            return INDEX_NOT_FOUND;
        }
        return seq.toString().indexOf(searchSeq.toString());
    }

    /**
     * 是否任一字符串为空白（对齐 commons-lang3 StringUtils.isAnyBlank）
     */
    public static boolean isAnyBlank(final CharSequence... css) {
        if (css == null || css.length == 0) {
            return false;
        }
        for (CharSequence cs : css) {
            if (isBlank(cs == null ? null : cs.toString())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 是否所有字符串为空白（对齐 commons-lang3 StringUtils.isAllBlank：空数组视为 true）
     */
    public static boolean isAllBlank(final CharSequence... css) {
        if (css == null || css.length == 0) {
            return true;
        }
        for (CharSequence cs : css) {
            if (isNotBlank(cs == null ? null : cs.toString())) {
                return false;
            }
        }
        return true;
    }

    /**
     * 去掉字符串末尾出现在 stripChars 中的任意字符（对齐 commons-lang3 StringUtils.stripEnd，
     * stripChars 视为字符集合而非子串）。
     */
    public static String stripEnd(String str, String stripChars) {
        if (str == null || stripChars == null) {
            return str;
        }
        int end = str.length();
        while (end > 0 && stripChars.indexOf(str.charAt(end - 1)) >= 0) {
            end--;
        }
        return str.substring(0, end);
    }

    /**
     * 判断字符串是否以指定前缀开头（对齐 commons-lang3 StringUtils.startsWith，
     * 两者均为 null 时返回 true）。
     */
    public static boolean startsWith(CharSequence str, CharSequence prefix) {
        if (str == null || prefix == null) {
            return str == null && prefix == null;
        }
        return str.toString().regionMatches(false, 0, prefix.toString(), 0, prefix.length());
    }

    /**
     * 判断字符串是否以指定前缀开头（忽略大小写，对齐 commons-lang3 StringUtils.startsWithIgnoreCase）。
     */
    public static boolean startsWithIgnoreCase(CharSequence str, CharSequence prefix) {
        if (str == null || prefix == null) {
            return str == null && prefix == null;
        }
        return str.toString().regionMatches(true, 0, prefix.toString(), 0, prefix.length());
    }

    /**
     * 字符串按分隔符转去重集合（对齐旧系统 StringUtils.str2Set，过滤空白、不去空格）。
     */
    public static Set<String> str2Set(String str, String sep) {
        return new HashSet<>(str2List(str, sep, true, false));
    }

    /**
     * 忽略大小写判断是否以指定后缀结尾（对齐 commons-lang3 StringUtils.endsWithIgnoreCase）
     */
    public static boolean endsWithIgnoreCase(final CharSequence str, final CharSequence suffix) {
        if (str == null || suffix == null || suffix.length() > str.length()) {
            return false;
        }
        return str.toString().regionMatches(true, str.length() - suffix.length(), suffix.toString(), 0, suffix.length());
    }

    /**
     * 判断是否以指定后缀列表中的任意一个结尾（对齐 commons-lang3 StringUtils.endsWithAny）
     */
    public static boolean endsWithAny(final CharSequence sequence, final CharSequence... searchStrings) {
        if (sequence == null || searchStrings == null) {
            return false;
        }
        for (CharSequence searchString : searchStrings) {
            if (searchString != null && endWith(sequence, searchString)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 若字符串以指定前缀开头则移除该前缀（对齐 commons-lang3 StringUtils.removeStart）
     */
    public static String removeStart(final String str, final String remove) {
        if (isEmpty(str) || isEmpty(remove)) {
            return str;
        }
        return startWith(str, remove) ? str.substring(remove.length()) : str;
    }

    /**
     * 下划线命名转换为驼峰命名（对齐 hutool StrUtil.toCamelCase：user_name -> userName）
     */
    public static String toCamelCase(CharSequence name) {
        if (name == null) {
            return null;
        }
        String name2 = name.toString();
        if (name2.indexOf('_') < 0) {
            return name2;
        }
        final int length = name2.length();
        final StringBuilder sb = new StringBuilder(length);
        boolean upperCase = false;
        for (int i = 0; i < length; i++) {
            char ch = name2.charAt(i);
            if (ch == '_') {
                upperCase = true;
            } else if (upperCase) {
                sb.append(Character.toUpperCase(ch));
                upperCase = false;
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    /**
     * 下划线命名转换为首字母大写的驼峰命名（对齐旧系统 StringUtils.convertToCamelCase：user_name -> UserName）
     */
    public static String convertToCamelCase(String name) {
        return upperFirst(toCamelCase(name));
    }

    /**
     * 驼峰转下划线命名（对齐 hutool StrUtil.toUnderlineCase：createTime -> create_time）
     */
    public static String toUnderScoreCase(String str) {
        if (str == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder(str.length());
        for (int i = 0; i < str.length(); i++) {
            char c = str.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0 && sb.length() > 0 && sb.charAt(sb.length() - 1) != '_') {
                    sb.append('_');
                }
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}