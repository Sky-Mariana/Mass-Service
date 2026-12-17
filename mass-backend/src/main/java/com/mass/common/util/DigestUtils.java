package com.mass.common.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 通用摘要工具，为会话 Token 和业务幂等请求生成 SHA-256 摘要。 */
public final class DigestUtils {
  /** 所属类：DigestUtils。用途：限制工具类实例化。 */
  private DigestUtils() {}

  /** 所属类：DigestUtils。用途：以 UTF-8 编码计算 SHA-256 摘要，不保留原始凭据。 */
  public static String sha256(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
