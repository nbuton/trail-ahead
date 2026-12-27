package android.util; public class Log { public static int i(String t, String s){System.err.println(s);return 0;} public static int w(String t, Throwable e){e.printStackTrace();return 0;} }
