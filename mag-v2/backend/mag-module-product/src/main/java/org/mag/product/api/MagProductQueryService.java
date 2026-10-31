package org.mag.product.api;

import org.mag.product.entity.MagCalibCoeff;
import org.mag.product.entity.MagMapProduct;
import org.mag.product.entity.MagProdJob;
import org.mag.product.entity.MagProdNode;

import java.util.List;

/**
 * 产品域对外查询门面。
 */
public interface MagProductQueryService {

    List<MagMapProduct> listMapProductsRecent(int limit);

    List<MagProdJob> listProdJobsByPriority(int limit);

    List<MagProdJob> listFailedRecent(int limit);

    List<MagCalibCoeff> listCalibCoeffsRecent(int limit);

    List<MagProdNode> listProdNodes(int limit);
}
