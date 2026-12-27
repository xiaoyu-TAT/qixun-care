package com.zzyl.nursing.iot;

import com.zzyl.nursing.booking.BookingPage;
import com.zzyl.nursing.vo.MemberContractVo;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.apache.ibatis.session.ResultContext;
import org.apache.ibatis.session.ResultHandler;

/** 在同一次授权查询中计算整份有序列表的版本和总数，只保留请求页。 */
final class ContractPageCollector implements ResultHandler<MemberContractVo>
{
    private final long offset;
    private final int size;
    private final List<MemberContractVo> records = new ArrayList<>();
    private final MessageDigest digest;
    private final ByteBuffer fieldLength = ByteBuffer.allocate(Integer.BYTES);
    private long total;

    ContractPageCollector(long member, BookingPage query)
    {
        size = query.getPageSize();
        offset = (query.getPageNum() - 1L) * size;
        try
        {
            digest = MessageDigest.getInstance("SHA-256");
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException(e);
        }
        include(member);
    }

    @Override
    public void handleResult(ResultContext<? extends MemberContractVo> context)
    {
        MemberContractVo row = context.getResultObject();
        // 续签可能只改变同一天内的排序，按完整时间计算版本。
        include(row.getContractId());
        include(row.getContractNo());
        include(row.getElderName());
        include(row.getSignDate());
        include(row.getStartTime());
        include(row.getEndTime());
        include(row.getStatus());
        if (total >= offset && records.size() < size)
        {
            records.add(row);
        }
        total++;
    }

    private void include(Object value)
    {
        // 每个字段以字节长度开头，避免姓名中的分隔符造成歧义，-1 单独表示空值。
        byte[] bytes = value == null ? null : value.toString().getBytes(StandardCharsets.UTF_8);
        digest.update(fieldLength.putInt(0, bytes == null ? -1 : bytes.length).array());
        if (bytes != null)
        {
            digest.update(bytes);
        }
    }

    MemberContractVo.Page finish()
    {
        String revision = Base64.getUrlEncoder().withoutPadding().encodeToString(digest.digest());
        return new MemberContractVo.Page(records, total, (total + size - 1) / size, revision);
    }
}
