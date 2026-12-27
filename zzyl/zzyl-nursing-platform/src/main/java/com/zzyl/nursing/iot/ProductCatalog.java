package com.zzyl.nursing.iot;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * 按 IoTDA 应用同步和缓存产品目录，校验设备接入时选择的产品。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
public class ProductCatalog
{
    private final IotGateway cloud;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final IotSettings settings;

    private String key()
    {
        return "zzyl:iot:products:" + settings.getAppId();
    }

    public List<Product> sync()
    {
        List<Product> products = cloud.products();
        try
        {
            // 全部分页获取成功后再替换旧目录，防止中途失败导致设备无法编辑。
            redis.opsForValue().set(key(), json.writeValueAsString(products));
            return products;
        }
        catch (JsonProcessingException e)
        {
            throw new ServiceException("产品同步失败，请稍后重试。");
        }
    }

    public List<Product> list()
    {
        String value = redis.opsForValue().get(key());
        if (value == null)
        {
            return List.of();
        }
        try
        {
            return json.readValue(value, new TypeReference<List<Product>>() {});
        }
        catch (JsonProcessingException e)
        {
            throw new ServiceException("产品目录无法读取，请重新同步产品。");
        }
    }

    public Product require(String key)
    {
        if (Device.SAMPLE_PRODUCT.equals(key))
        {
            throw new ServiceException("离线样例仅供查看，请选择云端产品。");
        }
        return list().stream().filter(p -> p.getProductId().equals(key)).findFirst()
            .orElseThrow(() -> new ServiceException("未找到所属产品，请先同步产品再选择。"));
    }
}
