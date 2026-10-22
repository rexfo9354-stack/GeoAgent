/** 管理域（system / monitor）数据类型 */

export interface PageResult<T> {
  total: number;
  rows: T[];
}

export interface SysUser {
  userId?: string;
  deptId?: string;
  tenantId?: number;
  userName: string;
  nickName: string;
  userType?: string;
  email?: string;
  phoneNumber?: string;
  gender?: string;
  avatar?: string;
  status?: string;
  password?: string;
  loginIp?: string;
  loginDate?: string;
  remark?: string;
  createTime?: string;
  deptName?: string;
  roleIds?: string[];
  postIds?: string[];
}

/** GET /system/user/{id} 的返回体 */
export interface SysUserDetail {
  user: SysUser;
  roles: SysRole[];
  posts: SysPost[];
  roleIds: string[] | null;
  postIds: string[] | null;
}

export interface SysRole {
  roleId?: string;
  roleName: string;
  roleKey: string;
  roleSort: number;
  dataScope?: string;
  menuCheckStrictly?: boolean;
  deptCheckStrictly?: boolean;
  status?: string;
  remark?: string;
  createTime?: string;
  menuIds?: string[];
  deptIds?: string[];
  flag?: boolean;
  superAdmin?: boolean;
}

export interface SysPost {
  postId?: string;
  postCode?: string;
  postName?: string;
  postSort?: number;
  status?: string;
}

export interface SysMenu {
  menuId?: string;
  menuName: string;
  parentId: string | number;
  orderNum: number;
  path?: string;
  component?: string;
  queryParam?: string;
  isFrame?: string;
  isCache?: string;
  menuType: string;
  visible?: string;
  status?: string;
  perms?: string;
  icon?: string;
  activeMenu?: string;
  ext?: string;
  remark?: string;
  createTime?: string;
  children?: SysMenu[];
}

export interface SysDictType {
  dictId?: string;
  dictName: string;
  dictType: string;
  remark?: string;
  createTime?: string;
}

export interface SysDictData {
  dictCode?: string;
  dictSort: number;
  dictLabel: string;
  dictValue: string;
  dictType: string;
  cssClass?: string;
  listClass?: string;
  isDefault?: string;
  remark?: string;
  createTime?: string;
}

export interface SysConfig {
  configId?: string;
  configName: string;
  configKey: string;
  configValue: string;
  configType?: string;
  remark?: string;
  createTime?: string;
}

export interface OnlineUser {
  tokenId: string;
  userName: string;
  deptName?: string;
  deviceType?: string;
  browser?: string;
  os?: string;
  ipaddr: string;
  loginLocation?: string;
  loginTime?: string;
  clientKey?: string;
}

export interface OperLog {
  operId: string;
  title: string;
  businessType: number;
  method?: string;
  requestMethod?: string;
  operatorType?: number;
  operName?: string;
  deptName?: string;
  operUrl?: string;
  operIp?: string;
  operLocation?: string;
  operParam?: string;
  jsonResult?: string;
  status?: number;
  errorMsg?: string;
  operTime?: string;
  costTime?: number;
}

export interface LoginInfo {
  infoId: string;
  userName: string;
  clientKey?: string;
  deviceType?: string;
  status?: string;
  ipaddr: string;
  loginLocation?: string;
  browser?: string;
  os?: string;
  msg?: string;
  loginTime?: string;
}

/** 部门（扁平列表 / 树） */
export interface SysDept {
  deptId: string;
  parentId: string | number;
  deptName: string;
  orderNum?: number;
  leader?: string;
  phone?: string;
  email?: string;
  status?: string;
  children?: SysDept[];
}

/** 通用树节点（deptTree / treeselect 返回） */
export interface TreeNode {
  id: string;
  label: string;
  parentId?: string | number;
  children?: TreeNode[];
}
