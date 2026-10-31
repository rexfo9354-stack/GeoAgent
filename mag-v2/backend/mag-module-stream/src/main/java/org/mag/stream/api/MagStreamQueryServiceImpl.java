package org.mag.stream.api;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.stream.domain.entity.MagTransferJob;
import org.mag.stream.domain.mapper.MagTransferJobMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MagStreamQueryServiceImpl implements MagStreamQueryService {

    private final MagTransferJobMapper transferJobMapper;

    @Override
    public List<MagTransferJob> listTransferJobsRecent(int limit) {
        int n = Math.max(1, Math.min(limit, 2000));
        return transferJobMapper.selectList(new LambdaQueryWrapper<MagTransferJob>()
            .orderByDesc(MagTransferJob::getCreatedAt)
            .last("LIMIT " + n));
    }
}
