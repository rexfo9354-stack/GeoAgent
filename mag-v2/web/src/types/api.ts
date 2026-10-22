export interface ApiResult<T = unknown> {
  code: number;
  msg: string;
  data: T;
}

export interface LoginBody {
  username: string;
  password: string;
  /** 多租户登录所选租户 ID */
  tenantId?: number;
}

export interface LoginVo {
  access_token: string;
  expire_in: number;
  client_id: string;
}

export interface UserMe {
  userId: number;
  userName: string;
  nickName: string;
  avatar?: string;
  tenantId?: number;
  tenantName?: string;
  roles: string[];
  perms: string[];
}

/** 后端 /system/menu/getRouters 返回的路由节点（RBAC 菜单树） */
export interface RouterMeta {
  title?: string;
  icon?: string;
}

export interface RouterVo {
  name?: string;
  path: string;
  component?: string;
  meta?: RouterMeta;
  children?: RouterVo[];
}
