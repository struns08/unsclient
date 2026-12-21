package me.bleento.legit.client.util;

public class Utils {

    private Utils() {}

    public static double NoiseNum(double num, double range){
        double rand = (Math.random() - 0.5) * 2;
        return num + range * rand;
    }
    public static double NoisePer(double num, double range){
        double rand = (Math.random() - 0.5) * 2;
        return num * (1 + rand * range);
    }
}
