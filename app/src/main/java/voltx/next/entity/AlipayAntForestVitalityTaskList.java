package voltx.next.entity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import voltx.next.data.ConfigV2;
import voltx.next.data.ModelFields;
import voltx.next.data.modelFieldExt.SelectModelField;
import voltx.next.util.idMap.AntForestVitalityTaskListMap;

public class AlipayAntForestVitalityTaskList extends IdAndName {
    private static List<AlipayAntForestVitalityTaskList> list;

    public AlipayAntForestVitalityTaskList(String i, String n) {
        id = i;
        name = n;
    }

    public static List<AlipayAntForestVitalityTaskList> getList() {
        // 每次重建：自动拉黑会动态追加任务，静态缓存会让新任务永远不显示。
        list = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (Map.Entry<String, String> entry : AntForestVitalityTaskListMap.getMap().entrySet()) {
            list.add(new AlipayAntForestVitalityTaskList(entry.getKey(), entry.getValue()));
            names.add(entry.getKey());
        }
        try {
            ModelFields fields = ConfigV2.INSTANCE.getModelFieldsMap().get("AntForest");
            SelectModelField field = fields == null ? null
                    : (SelectModelField) fields.get("AntForestVitalityTaskList");
            if (field != null) {
                for (String selected : field.getValue()) {
                    if (selected != null && !selected.isEmpty() && names.add(selected)) {
                        list.add(new AlipayAntForestVitalityTaskList(selected, selected));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    public static void remove(String id) {
        getList();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(id)) {
                list.remove(i);
                break;
            }
        }
    }

}
