package org.mag.infra.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 个别机器调用在共享密钥和来源地址都符合时，可以不带登录态。
 * 浏览器路径仍走 Sa-Token。
 */
public interface MagUnauthenticatedPermit {

    boolean permit(HttpServletRequest request);
}
