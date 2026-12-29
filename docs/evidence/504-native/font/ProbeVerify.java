public class ProbeVerify {
    public static void main(String[] args) throws Exception {
        for (String simple : new String[]{"FontManager","FontSet"}) {
            Class<?> target = Class.forName("net.minecraft.client.gui.font." + simple, false, ProbeVerify.class.getClassLoader());
            System.out.println(target.getDeclaredField(simple.equals("FontSet")?"fpClosed":"fpPhase"));
            System.out.println(target.getDeclaredMethods().length + " methods verified without initializing " + simple);
        }
    }
}
