package org.mag.product.api;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.product.entity.MagCalibCoeff;
import org.mag.product.entity.MagMapProduct;
import org.mag.product.entity.MagProdJob;
import org.mag.product.entity.MagProdNode;
import org.mag.product.mapper.MagCalibCoeffMapper;
import org.mag.product.mapper.MagMapProductMapper;
import org.mag.product.mapper.MagProdJobMapper;
import org.mag.product.mapper.MagProdNodeMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MagProductQueryServiceImpl implements MagProductQueryService {

    private final MagMapProductMapper mapProductMapper;
    private final MagProdJobMapper prodJobMapper;
    private final MagCalibCoeffMapper calibCoeffMapper;
    private final MagProdNodeMapper prodNodeMapper;

    @Override
    public List<MagMapProduct> listMapProductsRecent(int limit) {
        return mapProductMapper.selectList(new LambdaQueryWrapper<MagMapProduct>()
            .orderByDesc(MagMapProduct::getId)
            .last("LIMIT " + clamp(limit, 1, 2000)));
    }

    @Override
    public List<MagProdJob> listProdJobsByPriority(int limit) {
        return prodJobMapper.selectList(new LambdaQueryWrapper<MagProdJob>()
            .orderByAsc(MagProdJob::getPriority)
            .orderByAsc(MagProdJob::getId)
            .last("LIMIT " + clamp(limit, 1, 2000)));
    }

    @Override
    public List<MagProdJob> listFailedRecent(int limit) {
        return prodJobMapper.selectList(new LambdaQueryWrapper<MagProdJob>()
            .eq(MagProdJob::getStatus, "FAILED")
            .orderByDesc(MagProdJob::getUpdatedAt)
            .last("LIMIT " + clamp(limit, 1, 500)));
    }

    @Override
    public List<MagCalibCoeff> listCalibCoeffsRecent(int limit) {
        return calibCoeffMapper.selectList(new LambdaQueryWrapper<MagCalibCoeff>()
            .orderByDesc(MagCalibCoeff::getUpdatedAt)
            .last("LIMIT " + clamp(limit, 1, 2000)));
    }

    @Override
    public List<MagProdNode> listProdNodes(int limit) {
        return prodNodeMapper.selectList(new LambdaQueryWrapper<MagProdNode>()
            .orderByAsc(MagProdNode::getId)
            .last("LIMIT " + clamp(limit, 1, 500)));
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(v, max));
    }
}
