package org.mag.common.core.exception;

/**
 * 用户类业务异常（认证/账户）。
 *
 * @author mag-v2
 */
public class UserException extends ServiceException {

    public UserException(String message) {
        super(message);
    }

    public UserException(String message, Object... args) {
        super(message, args);
    }
}