<script setup lang="ts">
import { computed, ref } from 'vue';
import katex from 'katex';
import 'katex/dist/katex.min.css';

type Status = '未实现' | '仅表结构' | '部分字段' | '已实现';

interface FormulaRow {
  id: string;
  cat: string;
  name: string;
  latex: string;
  usage: string;
  symbols: string;
  stage: string;
  status: Status;
}

/** 地磁平台数学方法与公式清单（对应《地磁系统总体设计架构与3D GIS空间可视化方案》） */
const ROWS: FormulaRow[] = [
  {
    id: 'M01',
    cat: '主磁场模型',
    name: '拉普拉斯方程',
    latex: '\\nabla^{2}V=0',
    usage: '无源区磁场势必须满足的约束，是球谐展开的前提',
    symbols: 'V：磁标量势；∇²：拉普拉斯算子',
    stage: '主场改正',
    status: '未实现'
  },
  {
    id: 'M02',
    cat: '主磁场模型',
    name: '球谐展开（IGRF/WMM）',
    latex:
      'V(r,\\theta,\\varphi,t)=a\\sum_{n=1}^{N}\\left(\\frac{a}{r}\\right)^{n+1}\\sum_{m=0}^{n}\\left[g_n^m(t)\\cos m\\varphi+h_n^m(t)\\sin m\\varphi\\right]P_n^m(\\cos\\theta)',
    usage: '把地球主磁场写成"球谐级数"，用一组系数描述全球磁场',
    symbols: 'a≈6371.2km 地球半径；r,θ,φ 球坐标；g,h 球谐系数；P 施密特归一化勒让德函数',
    stage: '主场改正',
    status: '部分字段'
  },
  {
    id: 'M03',
    cat: '主磁场模型',
    name: '球坐标三分量',
    latex:
      '\\begin{aligned}B_r&=-\\frac{\\partial V}{\\partial r}=\\sum_{n=1}^{N}(n+1)\\left(\\frac{a}{r}\\right)^{n+2}\\sum_{m=0}^{n}\\left[g_n^m\\cos m\\varphi+h_n^m\\sin m\\varphi\\right]P_n^m(\\cos\\theta)\\\\[2pt]B_\\theta&=-\\frac{1}{r}\\frac{\\partial V}{\\partial\\theta},\\qquad B_\\varphi=-\\frac{1}{r\\sin\\theta}\\frac{\\partial V}{\\partial\\varphi}\\end{aligned}',
    usage: '由势函数求垂向、南北向、东西向三个磁场分量',
    symbols: 'B_r 径向（垂向）；B_θ 南北向；B_φ 东西向；∂ 偏导数',
    stage: '主场改正',
    status: '部分字段'
  },
  {
    id: 'M04',
    cat: '主磁场模型',
    name: '长期变化（年变率）',
    latex:
      '\\begin{aligned}g_n^m(t)&=g_n^m(t_0)+\\dot{g}_n^m\\,(t-t_0)\\\\h_n^m(t)&=h_n^m(t_0)+\\dot{h}_n^m\\,(t-t_0)\\end{aligned}',
    usage: '球谐系数随时间线性外推，得到任意年份的磁场',
    symbols: 't₀ 模型参考历元；ġ、ḣ 年变率（每年变化量）',
    stage: '主场改正',
    status: '未实现'
  },
  {
    id: 'M05',
    cat: '主磁场模型',
    name: '总场 / 磁倾角 / 磁偏角',
    latex:
      'F=\\sqrt{B_N^{2}+B_E^{2}+B_D^{2}},\\quad I=\\arctan\\frac{-B_D}{\\sqrt{B_N^{2}+B_E^{2}}},\\quad D=\\arctan\\frac{B_E}{B_N}',
    usage: '模型输出与磁力仪实测总场直接比对',
    symbols: 'B_N/B_E/B_D 北/东/下分量；F 总场；I 倾角；D 偏角',
    stage: '主场改正',
    status: '部分字段'
  },
  {
    id: 'O01',
    cat: '观测与改正',
    name: '观测方程',
    latex:
      'F_{obs}(t)=F_{main}(\\mathbf{x},t)+F_{diurnal}(t)+F_{platform}(t)+\\Delta T_{anomaly}(\\mathbf{x})+\\varepsilon(t)',
    usage: '把一次观测拆成四类贡献，是所有改正的出发点',
    symbols: 'F_main 主磁场；F_diurnal 日变；F_platform 平台干扰；ΔT 磁异常；ε 噪声',
    stage: '预处理',
    status: '未实现'
  },
  {
    id: 'O02',
    cat: '观测与改正',
    name: '磁异常提取',
    latex:
      '\\Delta T(\\mathbf{x},t)=F_{obs}(\\mathbf{x},t)-F_{IGRF}(\\mathbf{x},t)-F_{diurnal}(t)-F_{platform}(t)',
    usage: '逐点扣除主场、日变、平台干扰。三项输入齐了才进入 ΔT；缺哪一项就在结果里标明未减',
    symbols: 'F_obs 实测总场；F_IGRF 模型主场；ΔT 待建图的磁异常',
    stage: '预处理',
    status: '已实现'
  },
  {
    id: 'O03',
    cat: '观测与改正',
    name: '日变改正',
    latex:
      '\\begin{aligned}F_{diurnal}(t)&=F_{base}(t)-\\bar{F}_{base}\\\\F_{corr}(t)&=F_{obs}(t)-F_{diurnal}(t)\\end{aligned}',
    usage: '用日变站同步观测扣除太阳活动引起的日变化。日均值来自该站本次会话中已经见到的总场',
    symbols: 'F_base 日变站读数；F̄_base 其日均值；F_corr 改正后观测',
    stage: '预处理',
    status: '已实现'
  },
  {
    id: 'O04',
    cat: '观测与改正',
    name: '日变时空插值',
    latex: 'T_d(\\mathbf{x},t)=\\sum_{k}w_k(t)\\,T_{base,k}(\\mathbf{x}),\\quad \\sum_k w_k(t)=1',
    usage: '多个日变站时按距离倒数加权，权重和为 1',
    symbols: 'w_k 第 k 个日变站权重（距离倒数）',
    stage: '预处理',
    status: '已实现'
  },
  {
    id: 'O05',
    cat: '观测与改正',
    name: '杆臂修正',
    latex: '\\mathbf{r}_{sensor}^{n}=\\mathbf{r}_{body}^{n}+\\mathbf{C}_b^{n}\\,\\mathbf{l}_b',
    usage: '传感器不在载体中心时，把观测位置归算到载体中心',
    symbols: 'r_sensor/r_body 传感器与载体位置；C 姿态旋转矩阵；l 杆臂向量',
    stage: '坐标统一',
    status: '未实现'
  },
  {
    id: 'O06',
    cat: '观测与改正',
    name: '坐标转换（大地 ↔ 直角）',
    latex:
      'e^{2}=1-\\frac{b^{2}}{a^{2}},\\quad N=\\frac{a}{\\sqrt{1-e^{2}\\sin^{2}\\varphi}}\\\\[2pt]X=(N+h)\\cos\\varphi\\cos\\lambda,\\quad Y=(N+h)\\cos\\varphi\\sin\\lambda,\\quad Z=\\left[N(1-e^{2})+h\\right]\\sin\\varphi',
    usage: 'WGS84 经纬高换到地心直角坐标。球上有经纬度时会算出 ECEF',
    symbols: 'a/b 椭球长短半轴；e 偏心率；φ/λ 纬度/经度；h 椭球高；N 卯酉圈曲率半径',
    stage: '坐标统一',
    status: '已实现'
  },
  {
    id: 'C01',
    cat: '传感器标定',
    name: '三轴磁力计误差模型',
    latex: '\\mathbf{b}_{meas}=\\mathbf{A}\\,\\mathbf{b}_{true}+\\mathbf{b}_{0}+\\boldsymbol{\\varepsilon},\\quad \\mathbf{A}=\\mathbf{S}\\mathbf{R}',
    usage: '描述刻度误差、轴间不正交、零偏。系数里有 A 和 b₀ 时按 A⁻¹(b−b₀) 还原',
    symbols: 'b_meas 测量值；b_true 真值；S 刻度矩阵；R 安装/非正交矩阵；b₀ 零偏',
    stage: '传感器标定',
    status: '已实现'
  },
  {
    id: 'C02',
    cat: '传感器标定',
    name: '椭球拟合',
    latex: '\\mathbf{b}^{\\top}\\mathbf{Q}\\,\\mathbf{b}+\\mathbf{p}^{\\top}\\mathbf{b}+r=0',
    usage: '至少 9 个不共面样本拟合 bᵀQb + pᵀb = 1，解出二次型',
    symbols: 'b 三轴测量向量；Q（3×3）、p（3×1）为待拟合参数',
    stage: '传感器标定',
    status: '已实现'
  },
  {
    id: 'C03',
    cat: '传感器标定',
    name: '标定参数还原与校正',
    latex:
      '\\mathbf{b}_{0}=-\\tfrac{1}{2}\\mathbf{Q}^{-1}\\mathbf{p},\\quad \\mathbf{M}\\propto\\mathbf{Q},\\quad \\mathbf{b}_{corr}=\\mathbf{M}^{1/2}\\left(\\mathbf{b}_{meas}-\\mathbf{b}_{0}\\right)',
    usage: '由二次型还原零偏，并用 M½(b−b₀) 得到校正向量。Q 的迹为负时先反号，使校正矩阵正定',
    symbols: 'b₀ 零偏；M 校正矩阵；b_corr 校正后磁向量',
    stage: '传感器标定',
    status: '已实现'
  },
  {
    id: 'C04',
    cat: '传感器标定',
    name: '标定残差',
    latex: 'RMS=\\sqrt{\\frac{1}{N}\\sum_{i=1}^{N}\\left(\\left\\|\\mathbf{b}_{corr,i}\\right\\|-B_{ref}\\right)^{2}}',
    usage: '校正模长相对参考场的均方根。标定记录里的 residual_rms 仍是入库值',
    symbols: 'N 样本数；B_ref 参考场强；‖·‖ 向量模长',
    stage: '传感器标定',
    status: '已实现'
  },
  {
    id: 'P01',
    cat: '平台磁补偿',
    name: 'Tolles–Lawson 模型',
    latex:
      '\\Delta F=\\sum_{i=1}^{3}a_i l_i+\\sum_{i=1}^{3}\\sum_{j=1}^{3}b_{ij}l_i l_j+\\sum_{i=1}^{3}\\sum_{j=1}^{3}c_{ij}l_i\\frac{dl_j}{dt}',
    usage: '有 a、b 系数和三分量时计算永久项与感生项。缺上一时刻时涡流项为 0 并标明',
    symbols: 'l_i 地磁场方向余弦；a 永久项；b 感生项；c 涡流项；t 时间',
    stage: '平台补偿',
    status: '已实现'
  },
  {
    id: 'P02',
    cat: '平台磁补偿',
    name: '补偿系数求解（岭回归）',
    latex:
      '\\mathbf{y}=\\mathbf{X}\\mathbf{c}+\\boldsymbol{\\varepsilon},\\quad \\hat{\\mathbf{c}}=\\left(\\mathbf{X}^{\\top}\\mathbf{X}+\\lambda\\mathbf{I}\\right)^{-1}\\mathbf{X}^{\\top}\\mathbf{y}',
    usage: '三类系数由机动飞行数据最小二乘求出；方向余弦列共线，必须加正则项',
    symbols: 'X 方向余弦设计矩阵；c 待求系数；λ 正则化系数；I 单位阵',
    stage: '平台补偿',
    status: '未实现'
  },
  {
    id: 'L01',
    cat: '测线平差',
    name: '交叉点差',
    latex: '\\delta_k=T_i(\\mathbf{x}_k)-T_j(\\mathbf{x}_k)',
    usage: '主测线与联络测线在同一交叉位置的读数之差',
    symbols: 'T_i/T_j 两条测线在同一位置的场值；δ 闭合差',
    stage: '航线平差',
    status: '未实现'
  },
  {
    id: 'L02',
    cat: '测线平差',
    name: '测线改正模型',
    latex: 'T_i^{corr}(\\mathbf{x})=T_i(\\mathbf{x})+a_i+b_i x+c_i y',
    usage: '每条测线用一个常数或低阶趋势面修正',
    symbols: 'a_i 常数项（零点漂移）；b_i、c_i 东西/南北向线性趋势',
    stage: '航线平差',
    status: '未实现'
  },
  {
    id: 'L03',
    cat: '测线平差',
    name: '平差正规方程',
    latex:
      '\\min\\sum\\left(T_{obs}-T_{model}\\right)^{2}+\\mu\\sum\\left(a_i-a_j\\right)^{2}\\ \\Rightarrow\\ \\left(\\mathbf{A}^{\\top}\\mathbf{A}+\\mu\\mathbf{B}^{\\top}\\mathbf{B}\\right)\\mathbf{x}=\\mathbf{A}^{\\top}\\mathbf{t}',
    usage: '同时最小化观测残差与交叉点闭合差，解出各测线修正量',
    symbols: 'A 观测方程矩阵；B 交叉点约束矩阵；μ 约束权重；x 修正量向量',
    stage: '航线平差',
    status: '未实现'
  },
  {
    id: 'L04',
    cat: '测线平差',
    name: '基准约束',
    latex: '\\sum_{i}a_i=0',
    usage: '固定整体基准，避免方程组秩亏、解不唯一',
    symbols: 'a_i 第 i 条测线的常数修正量',
    stage: '航线平差',
    status: '未实现'
  },
  {
    id: 'L05',
    cat: '测线平差',
    name: '抗差迭代重加权',
    latex:
      'w_i=\\begin{cases}1, & |v_i|\\le k_0\\\\ \\dfrac{k_0}{|v_i|}, & k_0<|v_i|\\le k_1\\\\[4pt] 0, & |v_i|>k_1\\end{cases}',
    usage: '按残差大小降权，抑制粗差把平差结果带偏（Huber / IGG3）',
    symbols: 'v_i 残差；k₀、k₁ 阈值（如 1.5σ、3σ）；w 权重',
    stage: '航线平差',
    status: '未实现'
  },
  {
    id: 'G01',
    cat: '网格化插值',
    name: '反距离加权（IDW）',
    latex: '\\hat{z}(\\mathbf{x}_0)=\\frac{\\sum_{i}w_i z_i}{\\sum_{i}w_i},\\quad w_i=\\frac{1}{d_i^{\\,p}}',
    usage: '最简单快速的网格化方法，适合初版磁图',
    symbols: 'd_i 到第 i 个采样点的距离；p 幂指数（常取 2）',
    stage: '网格化',
    status: '未实现'
  },
  {
    id: 'G02',
    cat: '网格化插值',
    name: '实验变差函数',
    latex:
      '\\gamma(h)=\\frac{1}{2N(h)}\\sum_{i=1}^{N(h)}\\left[Z(\\mathbf{x}_i)-Z(\\mathbf{x}_i+\\mathbf{h})\\right]^{2}',
    usage: '统计"距离 h 的两点差多少"，是克里金建模的基础',
    symbols: 'h 滞后距离；N(h) 该距离的点对数；Z 场值',
    stage: '网格化',
    status: '未实现'
  },
  {
    id: 'G03',
    cat: '网格化插值',
    name: '变差函数模型（球状）',
    latex:
      '\\gamma(h)=\\begin{cases}C_0+C\\left[1.5\\dfrac{h}{a}-0.5\\left(\\dfrac{h}{a}\\right)^{3}\\right], & h\\le a\\\\[4pt] C_0+C, & h>a\\end{cases}',
    usage: '把实验变差函数拟合成解析模型（另有指数、高斯模型）',
    symbols: 'C₀ 块金值；C 基台值；a 变程（相关距离）',
    stage: '网格化',
    status: '未实现'
  },
  {
    id: 'G04',
    cat: '网格化插值',
    name: '普通克里金方程组',
    latex:
      '\\begin{cases}\\sum_{j}\\lambda_j\\gamma(\\mathbf{x}_i,\\mathbf{x}_j)+\\mu=\\gamma(\\mathbf{x}_i,\\mathbf{x}_0), & i=1,\\dots,n\\\\[2pt]\\sum_{j}\\lambda_j=1\\end{cases}\\\\[4pt]\\hat{Z}(\\mathbf{x}_0)=\\sum_{j}\\lambda_j Z(\\mathbf{x}_j)',
    usage: '带无偏约束的最优线性无偏估计，可同时给出估计误差方差',
    symbols: 'λ 权重；μ 拉格朗日乘子；γ 变差函数；x₀ 待估格点',
    stage: '网格化',
    status: '未实现'
  },
  {
    id: 'G05',
    cat: '网格化插值',
    name: '最小曲率法',
    latex:
      '\\min\\iint\\left[\\left(\\frac{\\partial^{2}z}{\\partial x^{2}}\\right)^{2}+2\\left(\\frac{\\partial^{2}z}{\\partial x\\partial y}\\right)^{2}+\\left(\\frac{\\partial^{2}z}{\\partial y^{2}}\\right)^{2}\\right]dx\\,dy\\ \\Longleftrightarrow\\ \\nabla^{4}z=0',
    usage: '航空磁测常用，让网格面"尽量平滑"，避免测线方向条纹假异常',
    symbols: 'z 网格高程/场值；∇⁴ 双调和算子',
    stage: '网格化',
    status: '未实现'
  },
  {
    id: 'U01',
    cat: '位场延拓',
    name: '频率域向上延拓',
    latex:
      '\\mathcal{F}\\left[\\Delta T\\right]_h=\\mathcal{F}\\left[\\Delta T\\right]_0\\,e^{-k\\Delta h},\\quad k=\\sqrt{k_x^{2}+k_y^{2}}',
    usage: '把不同高度的观测换算到同一基准面，稳定可用',
    symbols: 'F[·] 傅里叶变换；k 波数；Δh 延拓高度差',
    stage: '高度处理',
    status: '未实现'
  },
  {
    id: 'U02',
    cat: '位场延拓',
    name: '向下延拓',
    latex: '\\mathcal{F}\\left[\\Delta T\\right]_h=\\mathcal{F}\\left[\\Delta T\\right]_0\\,e^{+k\\Delta h}',
    usage: '把高空观测换算到低空，但高频被无限放大，属病态运算',
    symbols: '同上；Δh 向下为正',
    stage: '高度处理',
    status: '未实现'
  },
  {
    id: 'U03',
    cat: '位场延拓',
    name: '正则化延拓算子',
    latex: 'H_{reg}(k)=\\frac{e^{k\\Delta h}}{1+\\left(k/k_c\\right)^{2p}}',
    usage: '加低通抑制噪声放大，让向下延拓可用',
    symbols: 'k_c 截止波数；p 阶数；H_reg 修正后的滤波器',
    stage: '高度处理',
    status: '未实现'
  },
  {
    id: 'U04',
    cat: '位场延拓',
    name: '高度归一化',
    latex: '\\Delta T_{norm}(x,y)=\\mathcal{E}_{h_{obs}\\rightarrow h_{ref}}\\left[\\Delta T_{obs}(x,y,h_{obs})\\right]',
    usage: '统一测区基准高度，供二维图与多高度产品使用',
    symbols: 'E 延拓算子；h_obs 实测高度；h_ref 基准高度',
    stage: '高度处理',
    status: '未实现'
  },
  {
    id: 'F01',
    cat: '场源正演',
    name: '磁偶极子场',
    latex:
      '\\mathbf{B}(\\mathbf{r})=\\frac{\\mu_0}{4\\pi}\\cdot\\frac{3\\left(\\mathbf{m}\\cdot\\hat{\\mathbf{r}}\\right)\\hat{\\mathbf{r}}-\\mathbf{m}}{r^{3}}',
    usage: '异常体正演与仿真数据生成的基础公式',
    symbols: 'μ₀ 真空磁导率；m 磁矩；r 观测距离；r̂ 单位方向',
    stage: '异常建模',
    status: '未实现'
  },
  {
    id: 'F02',
    cat: '场源正演',
    name: '磁化强度',
    latex: '\\mathbf{M}=\\kappa\\mathbf{H}+\\mathbf{M}_r',
    usage: '感应磁化加剩余磁化，决定异常幅值与正负极性',
    symbols: 'κ 磁化率；H 主磁场；M_r 剩余磁化强度',
    stage: '异常建模',
    status: '未实现'
  },
  {
    id: 'F03',
    cat: '场源正演',
    name: '欧拉反褶积',
    latex:
      '(x-x_0)\\frac{\\partial T}{\\partial x}+(y-y_0)\\frac{\\partial T}{\\partial y}+(z-z_0)\\frac{\\partial T}{\\partial z}=N\\left(B-T\\right)',
    usage: '估计场源深度与结构指数；反演非唯一，只能作约束参考',
    symbols: '(x₀,y₀,z₀) 场源位置；N 结构指数；B 区域背景场',
    stage: '异常建模',
    status: '未实现'
  },
  {
    id: 'A01',
    cat: '地磁匹配',
    name: '均方差准则（MSD）',
    latex:
      'D(x,y,\\psi)=\\frac{1}{N}\\sum_{i=1}^{N}\\left[m_i-s_i(x,y,\\psi)\\right]^{2},\\quad (x^{*},y^{*},\\psi^{*})=\\arg\\min D',
    usage: 'MAGCOM 类批相关匹配的基本判据：找出最像的位置和航向',
    symbols: 'm_i 实测序列；s_i 地图序列；ψ 航向；* 表示最优解',
    stage: '地磁匹配',
    status: '未实现'
  },
  {
    id: 'A02',
    cat: '地磁匹配',
    name: '归一化互相关（NCC）',
    latex:
      '\\rho=\\frac{\\sum_{i}\\left(m_i-\\bar{m}\\right)\\left(s_i-\\bar{s}\\right)}{\\sqrt{\\sum_{i}\\left(m_i-\\bar{m}\\right)^{2}\\sum_{i}\\left(s_i-\\bar{s}\\right)^{2}}},\\quad (x^{*},y^{*},\\psi^{*})=\\arg\\max\\rho',
    usage: '对整体幅度漂移不敏感，比 MSD 更鲁棒',
    symbols: 'm̄、s̄ 两条序列的均值；ρ 相关系数（−1~1）',
    stage: '地磁匹配',
    status: '未实现'
  },
  {
    id: 'A03',
    cat: '地磁匹配',
    name: 'Huber 鲁棒损失',
    latex:
      '\\rho_\\delta(e)=\\begin{cases}\\dfrac{1}{2}e^{2}, & |e|\\le\\delta\\\\[4pt]\\delta\\left(|e|-\\dfrac{1}{2}\\delta\\right), & |e|>\\delta\\end{cases}',
    usage: '误差小按平方惩罚、误差大改为线性，防止粗差主导匹配',
    symbols: 'e 残差；δ 切换阈值',
    stage: '地磁匹配',
    status: '未实现'
  },
  {
    id: 'A04',
    cat: '地磁匹配',
    name: 'FFT 加速相关',
    latex: '\\mathcal{F}\\left[m\\star s\\right]=\\overline{\\mathcal{F}[m]}\\cdot\\mathcal{F}[s]',
    usage: '用卷积定理把逐点搜索的 O(N²) 降到 O(N log N)',
    symbols: '⋆ 相关运算；横线表示复共轭；F[·] 傅里叶变换',
    stage: '地磁匹配',
    status: '未实现'
  },
  {
    id: 'B01',
    cat: '贝叶斯滤波',
    name: '贝叶斯递推',
    latex:
      'p(\\mathbf{x}_k\\mid\\mathbf{z}_{1:k})\\propto p(\\mathbf{z}_k\\mid\\mathbf{x}_k)\\int p(\\mathbf{x}_k\\mid\\mathbf{x}_{k-1})\\,p(\\mathbf{x}_{k-1}\\mid\\mathbf{z}_{1:k-1})\\,d\\mathbf{x}_{k-1}',
    usage: '所有地磁滤波（EKF/UKF/PF）共同的理论母公式',
    symbols: 'x 状态；z 观测；p 概率密度；∝ 正比于',
    stage: '在线定位',
    status: '未实现'
  },
  {
    id: 'B02',
    cat: '贝叶斯滤波',
    name: '扩展卡尔曼滤波（EKF）',
    latex:
      '\\begin{aligned}\\hat{\\mathbf{x}}_k^{-}&=\\mathbf{f}(\\hat{\\mathbf{x}}_{k-1},\\mathbf{u}_k),\\quad \\mathbf{P}_k^{-}=\\mathbf{F}\\mathbf{P}_{k-1}\\mathbf{F}^{\\top}+\\mathbf{Q}\\\\[2pt]\\mathbf{K}_k&=\\mathbf{P}_k^{-}\\mathbf{H}^{\\top}\\left(\\mathbf{H}\\mathbf{P}_k^{-}\\mathbf{H}^{\\top}+\\mathbf{R}\\right)^{-1}\\\\[2pt]\\hat{\\mathbf{x}}_k&=\\hat{\\mathbf{x}}_k^{-}+\\mathbf{K}_k\\left(\\mathbf{z}_k-\\mathbf{h}(\\hat{\\mathbf{x}}_k^{-})\\right),\\quad \\mathbf{P}_k=\\left(\\mathbf{I}-\\mathbf{K}_k\\mathbf{H}\\right)\\mathbf{P}_k^{-}\\end{aligned}',
    usage: '线性化后做卡尔曼更新，把磁场观测作为量测',
    symbols: 'F=∂f/∂x 状态雅可比；H=∂h/∂x 观测雅可比；Q/R 过程/观测噪声；K 增益；P 协方差',
    stage: '在线定位',
    status: '未实现'
  },
  {
    id: 'B03',
    cat: '贝叶斯滤波',
    name: '无迹卡尔曼滤波（UKF）',
    latex:
      '\\begin{aligned}\\boldsymbol{\\chi}_0&=\\bar{\\mathbf{x}},\\quad \\boldsymbol{\\chi}_i=\\bar{\\mathbf{x}}\\pm\\sqrt{(n+\\lambda)\\mathbf{P}}_i,\\quad \\lambda=\\alpha^{2}(n+\\kappa)-n\\\\[2pt]W_0^{m}&=\\frac{\\lambda}{n+\\lambda},\\quad W_0^{c}=\\frac{\\lambda}{n+\\lambda}+\\left(1-\\alpha^{2}+\\beta\\right),\\quad W_i^{m}=W_i^{c}=\\frac{1}{2(n+\\lambda)}\\end{aligned}',
    usage: '不需求雅可比，适合强非线性的磁观测模型',
    symbols: 'χ 采样点（sigma 点）；λ 缩放参数；α/β/κ 调参；W 权重',
    stage: '在线定位',
    status: '未实现'
  },
  {
    id: 'B04',
    cat: '贝叶斯滤波',
    name: '粒子滤波（SIR）',
    latex:
      'w_k^{i}\\propto w_{k-1}^{i}\\,p(\\mathbf{z}_k\\mid\\mathbf{x}_k^{i}),\\quad N_{eff}=\\frac{1}{\\sum_{i}\\left(w_k^{i}\\right)^{2}}',
    usage: '用一堆带权样本表示任意形状的后验，适配多峰情形',
    symbols: 'w 粒子权重；N_eff 有效粒子数（过小则重采样）',
    stage: '在线定位',
    status: '未实现'
  },
  {
    id: 'B05',
    cat: '贝叶斯滤波',
    name: 'Rao-Blackwell 化粒子滤波',
    latex:
      'p(\\mathbf{x}_l,\\mathbf{x}_n\\mid\\mathbf{z})=p(\\mathbf{x}_l\\mid\\mathbf{x}_n,\\mathbf{z})\\,p(\\mathbf{x}_n\\mid\\mathbf{z})',
    usage: '线性部分用卡尔曼精确积分，只对非线性部分撒粒子，降维提速',
    symbols: 'x_l 条件线性子状态；x_n 非线性子状态',
    stage: '在线定位',
    status: '未实现'
  },
  {
    id: 'I01',
    cat: '惯导与PDR',
    name: '姿态四元数微分',
    latex: '\\dot{\\mathbf{q}}=\\frac{1}{2}\\,\\mathbf{q}\\otimes\\begin{bmatrix}0\\\\ \\boldsymbol{\\omega}^{b}\\end{bmatrix}',
    usage: '惯导姿态更新的核心方程',
    symbols: 'q 姿态四元数；⊗ 四元数乘法；ω^b 机体角速度',
    stage: '组合导航',
    status: '未实现'
  },
  {
    id: 'I02',
    cat: '惯导与PDR',
    name: '速度 / 位置方程',
    latex:
      '\\dot{\\mathbf{v}}^{n}=\\mathbf{C}_b^{n}\\mathbf{f}^{b}-\\left(2\\boldsymbol{\\omega}_{ie}^{n}+\\boldsymbol{\\omega}_{en}^{n}\\right)\\times\\mathbf{v}^{n}+\\mathbf{g}^{n},\\quad \\dot{\\mathbf{p}}^{n}=\\mathbf{v}^{n}',
    usage: '惯导的速度与位置递推（含哥氏项与重力）',
    symbols: 'C 姿态矩阵；f^b 比力；ω 地球/导航系角速度；g 重力',
    stage: '组合导航',
    status: '未实现'
  },
  {
    id: 'I03',
    cat: '惯导与PDR',
    name: '15 维误差状态卡尔曼',
    latex:
      '\\delta\\mathbf{x}=\\begin{bmatrix}\\delta\\mathbf{p}&\\delta\\mathbf{v}&\\delta\\boldsymbol{\\psi}&\\delta\\mathbf{b}_a&\\delta\\mathbf{b}_g\\end{bmatrix}^{\\top},\\quad \\delta\\dot{\\mathbf{x}}=\\mathbf{F}\\,\\delta\\mathbf{x}+\\mathbf{G}\\mathbf{w}',
    usage: 'INS / GNSS / 地磁融合的标准误差模型',
    symbols: 'δp 位置误差；δv 速度误差；δψ 姿态误差；b_a/b_g 加计/陀螺零偏',
    stage: '组合导航',
    status: '未实现'
  },
  {
    id: 'I04',
    cat: '惯导与PDR',
    name: 'PDR 步行推算与步长',
    latex:
      '\\mathbf{p}_k=\\mathbf{p}_{k-1}+L_k\\begin{bmatrix}\\cos\\psi_k\\\\ \\sin\\psi_k\\end{bmatrix},\\quad L=K\\left(a_{max}-a_{min}\\right)^{1/4}',
    usage: '行人/室内场景由步长与航向递推位置',
    symbols: 'L 步长；ψ 航向；a_max/a_min 加速度峰值与谷值；K 标定系数',
    stage: '行人定位',
    status: '未实现'
  },
  {
    id: 'E01',
    cat: '置信度与评估',
    name: '协方差误差椭圆',
    latex:
      '\\begin{aligned}\\lambda_{1,2}&=\\frac{1}{2}\\left[\\sigma_x^{2}+\\sigma_y^{2}\\pm\\sqrt{\\left(\\sigma_x^{2}-\\sigma_y^{2}\\right)^{2}+4\\sigma_{xy}^{2}}\\right]\\\\[2pt]a&=\\sqrt{\\lambda_1}\\sqrt{\\chi^{2}_{1-\\alpha,2}},\\quad b=\\sqrt{\\lambda_2}\\sqrt{\\chi^{2}_{1-\\alpha,2}},\\quad \\theta=\\frac{1}{2}\\arctan\\frac{2\\sigma_{xy}}{\\sigma_x^{2}-\\sigma_y^{2}}\\end{aligned}',
    usage: '把定位协方差画成置信椭圆（95% 时 χ²=5.991）',
    symbols: 'λ 特征值；a/b 长/短半轴；θ 椭圆倾角；χ² 卡方分位数',
    stage: '定位评估',
    status: '部分字段'
  },
  {
    id: 'E02',
    cat: '置信度与评估',
    name: '保护级（PL）',
    latex:
      'HPL=k_H\\,\\sigma_{major}\\quad \\mathrm{or}\\quad HPL=\\max_i\\left(SLOPE_i\\,\\sigma_i\\right)k_H,\\qquad VPL=k_V\\,\\sigma_{vertical}',
    usage: '导航完整性的告警门限，写入 nav_result.protection_level',
    symbols: 'σ_major 误差椭圆长轴标准差；SLOPE 故障投影斜率；k_H/k_V 放大系数',
    stage: '定位评估',
    status: '部分字段'
  },
  {
    id: 'E03',
    cat: '置信度与评估',
    name: '精度统计量',
    latex:
      '\\begin{aligned}RMSE&=\\sqrt{\\frac{1}{N}\\sum\\left(e_x^{2}+e_y^{2}\\right)},\\quad CEP_{50}\\approx0.589\\left(\\sigma_x+\\sigma_y\\right)\\\\[2pt]DRMS&=\\sqrt{\\sigma_x^{2}+\\sigma_y^{2}},\\quad 2DRMS=2\\cdot DRMS,\\quad R_{95}=F^{-1}(0.95)\\end{aligned}',
    usage: '定位精度与论文复现的核心对比指标',
    symbols: 'e_x/e_y 位置误差分量；F 误差累积分布；R95 95% 误差半径',
    stage: '定位评估',
    status: '未实现'
  },
  {
    id: 'Q01',
    cat: '质量指标',
    name: '交叉点差统计',
    latex:
      '\\delta_k=T_{main,k}-T_{tie,k};\\quad \\tilde{\\delta}=\\mathrm{median}(\\delta),\\quad RMSE_\\delta=\\sqrt{\\frac{1}{N}\\sum_{k}\\delta_k^{2}},\\quad P_{95}',
    usage: '测线平差后最核心的质量指标，写进质量报告',
    symbols: 'δ̃ 中位差；RMSE_δ 均方根；P95 95% 分位数',
    stage: '质量控制',
    status: '仅表结构'
  },
  {
    id: 'Q02',
    cat: '质量指标',
    name: '重复线差',
    latex: '\\Delta_{rep}=\\frac{1}{2N}\\sum_{k=1}^{N}\\left|T_{line1,k}-T_{line2,k}\\right|',
    usage: '同一条测线往返测量的一致性',
    symbols: 'T_line1/T_line2 往返两遍读数；N 采样点数',
    stage: '质量控制',
    status: '未实现'
  },
  {
    id: 'Q03',
    cat: '质量指标',
    name: '覆盖率',
    latex: 'C=\\frac{N_{covered}}{N_{total}}',
    usage: '对应 mag_coverage_cell 与 gap_checklist 的覆盖空洞统计',
    symbols: 'N_covered 已覆盖格点数；N_total 总格点数',
    stage: '质量控制',
    status: '仅表结构'
  },
  {
    id: 'Q04',
    cat: '质量指标',
    name: '高度质量',
    latex: '\\sigma_h=\\mathrm{std}\\left(h_{AGL}^{radar}-h_{GNSS}\\right)',
    usage: '评价飞行高度稳定性，直接影响延拓可靠性',
    symbols: 'h_AGL 雷达/激光离地高；h_GNSS 卫星高；std 标准差',
    stage: '质量控制',
    status: '未实现'
  },
  {
    id: 'Q05',
    cat: '质量指标',
    name: '定位误差累积分布',
    latex:
      'e_k=\\left\\|\\hat{\\mathbf{p}}_k-\\mathbf{p}_k^{truth}\\right\\|,\\quad F(e)=\\frac{1}{N}\\sum_{k}\\mathbf{1}\\left(e_k\\le e\\right)',
    usage: '画 CDF 曲线做定位性能对比',
    symbols: 'p̂ 估计位置；p^truth 真值；1(·) 指示函数；F 累积分布',
    stage: '质量控制',
    status: '未实现'
  },
  {
    id: 'N01',
    cat: '数值求解',
    name: '线性最小二乘',
    latex: '\\hat{\\mathbf{x}}=\\left(\\mathbf{A}^{\\top}\\mathbf{A}\\right)^{-1}\\mathbf{A}^{\\top}\\mathbf{b}',
    usage: '标定、补偿、平差普遍使用的求解器',
    symbols: 'A 设计矩阵；b 观测向量；x̂ 估计参数',
    stage: '算法底层',
    status: '未实现'
  },
  {
    id: 'N02',
    cat: '数值求解',
    name: 'Tikhonov 正则化',
    latex:
      '\\hat{\\mathbf{x}}=\\left(\\mathbf{A}^{\\top}\\mathbf{A}+\\lambda\\boldsymbol{\\Gamma}^{\\top}\\boldsymbol{\\Gamma}\\right)^{-1}\\mathbf{A}^{\\top}\\mathbf{b}',
    usage: '病态/秩亏问题的稳定求解（延拓、补偿）',
    symbols: 'λ 正则参数；Γ 正则矩阵（常取单位阵）',
    stage: '算法底层',
    status: '未实现'
  },
  {
    id: 'N03',
    cat: '数值求解',
    name: 'Levenberg–Marquardt',
    latex: '\\left(\\mathbf{J}^{\\top}\\mathbf{J}+\\mu\\mathbf{I}\\right)\\mathbf{h}=-\\mathbf{J}^{\\top}\\mathbf{r}',
    usage: '非线性最小二乘（椭球拟合、匹配位姿优化）',
    symbols: 'J 雅可比；r 残差；μ 阻尼系数；h 迭代步长',
    stage: '算法底层',
    status: '未实现'
  },
  {
    id: 'N04',
    cat: '数值求解',
    name: 'SVD 伪逆',
    latex: '\\mathbf{A}=\\mathbf{U}\\boldsymbol{\\Sigma}\\mathbf{V}^{\\top},\\quad \\mathbf{A}^{+}=\\mathbf{V}\\boldsymbol{\\Sigma}^{+}\\mathbf{U}^{\\top}',
    usage: '秩亏矩阵求最小范数解',
    symbols: 'U/V 正交阵；Σ 奇异值对角阵；A⁺ 伪逆',
    stage: '算法底层',
    status: '未实现'
  },
  {
    id: 'N05',
    cat: '数值求解',
    name: 'RTS 平滑',
    latex:
      '\\hat{\\mathbf{x}}_{k|N}=\\hat{\\mathbf{x}}_{k|k}+\\mathbf{C}_k\\left(\\hat{\\mathbf{x}}_{k+1|N}-\\hat{\\mathbf{x}}_{k+1|k}\\right)',
    usage: '离线后处理的最优平滑，用于建图阶段',
    symbols: 'k|N 用全部数据平滑；C 平滑增益',
    stage: '算法底层',
    status: '未实现'
  }
];

/** 预渲染 LaTeX，避免筛选时重复计算 */
const RENDERED = ROWS.map((row) => ({
  ...row,
  html: katex.renderToString(row.latex, {
    displayMode: true,
    throwOnError: false,
    strict: false
  })
}));

const keyword = ref('');
const catFilter = ref<string | undefined>(undefined);
const statusFilter = ref<string | undefined>(undefined);

const categories = computed(() => [...new Set(ROWS.map((r) => r.cat))]);

const filtered = computed(() =>
  RENDERED.filter((r) => {
    if (catFilter.value && r.cat !== catFilter.value) return false;
    if (statusFilter.value && r.status !== statusFilter.value) return false;
    if (keyword.value) {
      const k = keyword.value.toLowerCase();
      const hay = `${r.id} ${r.name} ${r.usage} ${r.symbols} ${r.stage}`.toLowerCase();
      if (!hay.includes(k)) return false;
    }
    return true;
  })
);

const stats = computed(() => ({
  total: ROWS.length,
  cats: categories.value.length,
  table: ROWS.filter((r) => r.status === '仅表结构').length,
  field: ROWS.filter((r) => r.status === '部分字段').length,
  done: ROWS.filter((r) => r.status === '已实现').length
}));

const STATUS_CLASS: Record<Status, string> = {
  未实现: 'st-none',
  仅表结构: 'st-table',
  部分字段: 'st-field',
  已实现: 'st-done'
};
</script>

<template>
  <div class="formula-page">
    <header class="page-head">
      <div class="head-left">
        <h2>地磁数学方法与公式</h2>
        <p>按"观测 → 改正 → 建图 → 定位 → 评估"整理，公式为教材式排版，附符号说明</p>
      </div>
      <div class="head-stats">
        <span>公式 <b>{{ stats.total }}</b></span>
        <span>分类 <b>{{ stats.cats }}</b></span>
        <span>仅表结构 <b class="warn">{{ stats.table }}</b></span>
        <span>部分字段 <b class="ok">{{ stats.field }}</b></span>
        <span>已实现 <b class="ok">{{ stats.done }}</b></span>
        <router-link class="lab-link" to="/pp/geomag-lab">打开地磁场实验室 →</router-link>
      </div>
    </header>

    <div class="toolbar">
      <el-input
        v-model="keyword"
        clearable
        placeholder="搜索方法名 / 用途 / 符号"
        style="width: 320px"
      />
      <el-select v-model="catFilter" clearable placeholder="全部分类" style="width: 180px">
        <el-option v-for="c in categories" :key="c" :label="c" :value="c" />
      </el-select>
      <el-select v-model="statusFilter" clearable placeholder="全部状态" style="width: 160px">
        <el-option label="未实现" value="未实现" />
        <el-option label="仅表结构" value="仅表结构" />
        <el-option label="部分字段" value="部分字段" />
        <el-option label="已实现" value="已实现" />
      </el-select>
      <span class="count">共 {{ filtered.length }} 条</span>
    </div>

    <div class="table-wrap">
      <table class="formula-table">
        <colgroup>
          <col style="width: 62px" />
          <col style="width: 104px" />
          <col style="width: 150px" />
          <col style="width: 430px" />
          <col style="width: 210px" />
          <col style="width: 210px" />
          <col style="width: 88px" />
          <col style="width: 84px" />
        </colgroup>
        <thead>
          <tr>
            <th>编号</th>
            <th>分类</th>
            <th>数学方法</th>
            <th>公式</th>
            <th>符号说明</th>
            <th>用途</th>
            <th>系统环节</th>
            <th>现状</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in filtered" :key="r.id">
            <td class="mono">{{ r.id }}</td>
            <td class="cat">{{ r.cat }}</td>
            <td class="name">{{ r.name }}</td>
            <td><div class="math" v-html="r.html" /></td>
            <td class="symbols">{{ r.symbols }}</td>
            <td class="usage">{{ r.usage }}</td>
            <td class="stage">{{ r.stage }}</td>
            <td><span class="status" :class="STATUS_CLASS[r.status]">{{ r.status }}</span></td>
          </tr>
          <tr v-if="!filtered.length">
            <td colspan="8" class="empty">没有匹配的公式</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<style scoped>
.formula-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 16px;
  border: 1px solid var(--hud-border, #1e3a5f);
  border-left: 3px solid var(--hud-accent, #00d4ff);
  background: linear-gradient(90deg, rgba(0, 212, 255, 0.08), transparent 60%);
}
.page-head h2 {
  margin: 0;
  font-size: 16px;
  letter-spacing: 0.5px;
  color: var(--hud-text, #e8f0fe);
}
.page-head p {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
}
.head-stats {
  display: flex;
  gap: 16px;
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
  font-family: var(--hud-mono, monospace);
}
.head-stats b {
  color: var(--hud-text, #e8f0fe);
  font-weight: 600;
}
.head-stats b.warn {
  color: #f0a020;
}
.head-stats b.ok {
  color: #00d4ff;
}
.lab-link {
  margin-left: 8px;
  color: var(--hud-accent, #00d4ff);
  text-decoration: none;
  white-space: nowrap;
}
.lab-link:hover {
  text-decoration: underline;
}
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.toolbar .count {
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
  font-family: var(--hud-mono, monospace);
}
.table-wrap {
  border: 1px solid var(--hud-border, #1e3a5f);
  background: var(--hud-panel, #0c1018);
  overflow-x: auto;
}
.formula-table {
  width: 100%;
  min-width: 1340px;
  border-collapse: collapse;
  table-layout: fixed;
  font-size: 12px;
}
.formula-table thead th {
  position: sticky;
  top: 0;
  z-index: 2;
  padding: 9px 10px;
  text-align: left;
  font-weight: 600;
  color: var(--hud-accent, #00d4ff);
  background: #101820;
  border-bottom: 1px solid rgba(0, 212, 255, 0.35);
  white-space: nowrap;
}
.formula-table tbody td {
  padding: 10px;
  vertical-align: middle;
  color: var(--hud-text, #d7e3f4);
  border-bottom: 1px solid rgba(30, 58, 95, 0.55);
}
.formula-table tbody tr:hover td {
  background: rgba(0, 212, 255, 0.045);
}
.mono {
  font-family: var(--hud-mono, monospace);
  color: var(--hud-muted, #6b8299);
}
.cat {
  color: var(--hud-accent-dim, #8aa4bb);
  white-space: nowrap;
}
.name {
  font-weight: 600;
  color: var(--hud-text, #e8f0fe);
  line-height: 1.5;
}
/* KaTeX 渲染区：教材式排版，浅色公式面板保证可读性 */
.math {
  padding: 8px 10px;
  background: #f8fbff;
  border: 1px solid rgba(30, 58, 95, 0.7);
  border-radius: 2px;
  overflow-x: auto;
  color: #16202c;
}
.math :deep(.katex-display) {
  margin: 0;
  text-align: left;
}
.math :deep(.katex) {
  font-size: 1.02em;
}
.symbols {
  color: #a7c4dd;
  line-height: 1.65;
}
.usage {
  color: var(--hud-accent-dim, #8aa4bb);
  line-height: 1.65;
}
.stage {
  white-space: nowrap;
  color: var(--hud-accent-dim, #8aa4bb);
}
.status {
  display: inline-block;
  padding: 1px 7px;
  font-size: 11px;
  line-height: 18px;
  border: 1px solid currentColor;
  white-space: nowrap;
}
.st-none {
  color: #e06c75;
}
.st-table {
  color: #f0a020;
}
.st-field {
  color: #00d4ff;
}
.st-done {
  color: #3fb950;
}
.empty {
  padding: 24px;
  text-align: center;
  color: var(--hud-muted, #6b8299);
}
</style>
