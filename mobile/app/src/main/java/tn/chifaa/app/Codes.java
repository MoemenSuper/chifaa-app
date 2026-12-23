package tn.chifaa.app;

import android.content.Context;
import android.view.LayoutInflater;
import android.widget.ArrayAdapter;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The closed lists of the data catalogue: the API speaks in codes ("Hair loss"), the screen in words ("Perte de cheveux").
 * Each list is a pair of arrays in codes.xml and labels.xml, in the same order.
 */
public enum Codes {
    AGE(R.array.age_codes, R.array.age_labels),
    GOVERNORATE(R.array.governorate_codes, R.array.governorate_labels),
    LANGUAGE(R.array.language_codes, R.array.language_labels),
    CANCER(R.array.cancer_codes, R.array.cancer_labels),
    PHASE(R.array.phase_codes, R.array.phase_labels),
    PERIOD(R.array.period_codes, R.array.period_labels),
    FACILITY(R.array.facility_codes, R.array.facility_labels),
    TREATMENT(R.array.treatment_codes, R.array.treatment_labels),
    EFFECT(R.array.effect_codes, R.array.effect_labels),
    SERVICE(R.array.service_codes, R.array.service_labels),
    COST(R.array.cost_codes, R.array.cost_labels),
    NEED(R.array.need_codes, R.array.need_labels),
    SOURCE(R.array.source_codes, R.array.source_labels),
    TOPIC(R.array.topic_codes, R.array.topic_labels),
    EVIDENCE(R.array.evidence_codes, R.array.evidence_labels),
    PURPOSE(R.array.purpose_codes, R.array.purpose_labels),
    REQUEST(R.array.request_codes, R.array.request_labels);

    private final int codes;
    private final int labels;

    Codes(int codes, int labels) {
        this.codes = codes;
        this.labels = labels;
    }

    public List<String> codes(Context context) {
        return Arrays.asList(context.getResources().getStringArray(codes));
    }

    public List<String> labels(Context context) {
        return Arrays.asList(context.getResources().getStringArray(labels));
    }

    /** An unknown code is shown as it is, so that a value added later in the API stays visible. */
    public String label(Context context, String code) {
        int index = codes(context).indexOf(code);
        return index < 0 ? code : labels(context).get(index);
    }

    public String labels(Context context, List<String> chosen) {
        List<String> words = new ArrayList<>();
        for (String code : chosen) {
            words.add(label(context, code));
        }
        return String.join(context.getString(R.string.list_separator), words);
    }

    /** Fills a drop-down menu. The chosen code is kept in the tag of the view. */
    public void fillMenu(MaterialAutoCompleteTextView menu, String selected) {
        Context context = menu.getContext();
        menu.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, labels(context)));
        menu.setTag(selected);
        menu.setText(selected == null ? "" : label(context, selected), false);
        menu.setOnItemClickListener((parent, view, position, id) -> {
            menu.setTag(codes(context).get(position));
            // An answer was missing and is now given: the message under the field goes away.
            ((TextInputLayout) menu.getParent().getParent()).setError(null);
        });
    }

    public static String chosen(MaterialAutoCompleteTextView menu) {
        return (String) menu.getTag();
    }

    public void fillChips(ChipGroup group, List<String> selected) {
        group.removeAllViews();
        Context context = group.getContext();
        for (String code : codes(context)) {
            addChip(group, code, label(context, code), selected.contains(code));
        }
    }

    public static Chip addChip(ChipGroup group, String code, String label, boolean checked) {
        Chip chip = (Chip) LayoutInflater.from(group.getContext()).inflate(R.layout.item_chip, group, false);
        chip.setId(android.view.View.generateViewId());
        chip.setText(label);
        chip.setTag(code);
        group.addView(chip);
        chip.setChecked(checked);
        return chip;
    }

    public static List<String> chosen(ChipGroup group) {
        List<String> chosen = new ArrayList<>();
        for (int id : group.getCheckedChipIds()) {
            chosen.add((String) group.findViewById(id).getTag());
        }
        return chosen;
    }
}
