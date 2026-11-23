-- 专业资料集合：IGRF 参考场、地磁异常、标定规程。
-- 文档正文由启动播种写入并向量化；这里只保证集合存在，关键词检索才有落点。

INSERT INTO kb_collection (tenant_id, code, name, description, chunk_strategy)
VALUES
    (0, 'igrf', 'IGRF 参考场', '国际地磁参考场模型说明，区分模型场与磁力仪实测', 'flat'),
    (1, 'igrf', 'IGRF 参考场', '国际地磁参考场模型说明，区分模型场与磁力仪实测', 'flat'),
    (0, 'geomag-anomaly', '地磁异常', '地壳磁异常与日变、参考场残差的区分', 'flat'),
    (1, 'geomag-anomaly', '地磁异常', '地壳磁异常与日变、参考场残差的区分', 'flat'),
    (0, 'calibration', '标定规程', '磁力仪标定与比测的平台作业要求', 'flat'),
    (1, 'calibration', '标定规程', '磁力仪标定与比测的平台作业要求', 'flat')
ON CONFLICT (tenant_id, code) DO NOTHING;
