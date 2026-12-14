package me.bbb908.alwyn.Util.Math;

import org.jetbrains.annotations.Nullable;

import java.util.*;

public class Collection {
    public List<Double> collectedList = new ArrayList<>();
    int listSize = 5;
    boolean block0s = true;

    public Collection(int collectionSize, boolean block0) {
        listSize = collectionSize;
        block0s = block0;
    }

    public void addItem(double num) {
        if (num == 0 && block0s) return;

        collectedList.add(num);

        if (collectedList.size() > listSize) {
            collectedList.remove(1);
        }
    }

    public void addRoundedItem(double num, int roundedPlaces) {
        if (num == 0 && block0s) return;

        num = Math.round(num*Math.pow(10,roundedPlaces))/Math.pow(10,roundedPlaces);

        collectedList.add(num);

        if (collectedList.size() > listSize) {
            collectedList.remove(1);
        }
    }

    public void clear() {
        collectedList.clear();
    }

    public double getHighestRepeats(boolean exempt0) {
        HashMap<Double,Integer> repeats = new HashMap<>();

        for (double num : collectedList) {
            repeats.put(num,repeats.getOrDefault(num,0) +1);
        }

        double hr = 0;
        double ha = 0;
        for (Map.Entry entry : repeats.entrySet()) {
            if ((Integer) entry.getValue() > ha) {
                ha = (Integer) entry.getValue();
                hr = (Double) entry.getKey();
            }
        }

        return hr;
    }

    public double getHighestRepeatsWithBounds(boolean exempt0,double min,double max) {
        HashMap<Double,Integer> repeats = new HashMap<>();

        for (double num : collectedList) {
            if (num > min && num < max) {
                repeats.put(num, repeats.getOrDefault(num, 0) + 1);
            }
        }

        double hr = 0;
        double ha = 0;
        for (Map.Entry entry : repeats.entrySet()) {
            if ((Integer) entry.getValue() > ha) {
                ha = (Integer) entry.getValue();
                hr = (Double) entry.getKey();
            }
        }

        return hr;
    }

    public int roundedResultAmount(int precisionMagnitude) {
        int rounded = 0;

        for (double num : collectedList) {
            if (Math.floor(num*(precisionMagnitude^10)) == num*(precisionMagnitude^10)) {
                rounded++;
            }
        }

        return rounded;
    }

    public double getRange() {
        return getPeak() - getTrough();
    }

    public double getAverageRepeats() {
        HashMap<Double,Integer> repeats = new HashMap<>();

        for (double num : collectedList) {
            repeats.put(num,repeats.getOrDefault(num,0) +1);
        }

        double avg = 0;

        for (Map.Entry entry : repeats.entrySet()) {
            avg += (Integer) entry.getValue();
        }

        avg/=repeats.size();

        return avg;

    }

    public int getNumOfHighestRepeats(boolean exempt0) {
        HashMap<Double,Integer> repeats = new HashMap<>();

        for (double num : collectedList) {
            repeats.put(num,repeats.getOrDefault(num,0) +1);
        }

        int ha = 0;
        for (Map.Entry entry : repeats.entrySet()) {
            if ((Integer) entry.getValue() > ha) {
                ha = (Integer) entry.getValue();
            }
        }

        return ha;
    }

    public int getNumOfHighestRepeatsWithBounds(double min, double max) {
        HashMap<Double,Integer> repeats = new HashMap<>();

        for (double num : collectedList) {
            if (num > min && num < max) {
                repeats.put(num, repeats.getOrDefault(num, 0) + 1);
            }
        }

        int ha = 0;
        for (Map.Entry entry : repeats.entrySet()) {
            if ((Integer) entry.getValue() > ha) {
                ha = (Integer) entry.getValue();
            }
        }

        return ha;
    }

    public int findLongestRepeatingSequenceLength() {
        int n = collectedList.size();
        List<Double> maxSequence = Collections.emptyList();
        Set<List<Double>> seen = new HashSet<>();

        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j <= n; j++) {
                List<Double> sub = collectedList.subList(i, j);

                if (seen.contains(sub)) {
                    if (sub.size() > maxSequence.size()) {
                        maxSequence = new ArrayList<>(sub);
                    }
                } else {
                    seen.add(sub);
                }
            }
        }

        return maxSequence.size();
    }

    public double getAverage() {
        double avg = 0;

        for (double num : collectedList) {
            avg += num;
        }

        return avg / collectedList.size();
    }

    public double getPercentIncreaseAverageToPeak() {
        return ((getPeak()-getAverage())/getAverage())*100;
    }

    public double getPeak() {
        double highest = -999;

        for (double object : collectedList) {
            if (object > highest) {
                highest = object;
            }
        }

        return highest;
    }

    public double getTrough() {
        double lowest = 999;

        for (double object : collectedList) {
            if (object < lowest) {
                lowest = object;
            }
        }

        return lowest;
    }

    public List<Double> getCollectedList() {
        return collectedList;
    }

    public int getListSize() {
        return collectedList.size();
    }
}
