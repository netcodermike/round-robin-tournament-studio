import java.awt.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

public class Tournament {
    record Match(int round,String home,String away){}
    record Score(int home,int away){}
    record SavedTournament(List<String> teams, Map<Integer,Score> scores){}
    static class Standing {String name;int played,points,forGoals,against;Standing(String n){name=n;}int difference(){return forGoals-against;}}
    static List<Match> schedule(List<String> names){
        if(names.size()<2||names.size()>32||new HashSet<>(names).size()!=names.size()||names.stream().anyMatch(String::isBlank))throw new IllegalArgumentException("Use 2–32 unique nonempty names");
        List<String> rotation=new ArrayList<>(names);if(rotation.size()%2==1)rotation.add(null);List<Match> out=new ArrayList<>();int n=rotation.size();
        for(int round=1;round<n;round++){
            for(int i=0;i<n/2;i++){String a=rotation.get(i),b=rotation.get(n-1-i);if(a!=null&&b!=null)out.add(round%2==1?new Match(round,a,b):new Match(round,b,a));}
            rotation.add(1,rotation.remove(n-1));
        }return out;
    }
    static List<Standing> standings(List<String> names,List<Match> matches,Map<Integer,Score> results){
        Map<String,Standing> table=new HashMap<>();for(String n:names)table.put(n,new Standing(n));
        for(var entry:results.entrySet()){
            if(entry.getKey()<0||entry.getKey()>=matches.size())throw new IllegalArgumentException("Invalid match index");Score s=entry.getValue();if(s.home<0||s.away<0||s.home>999||s.away>999)throw new IllegalArgumentException("Scores must be 0–999");
            Match m=matches.get(entry.getKey());Standing h=table.get(m.home),a=table.get(m.away);h.played++;a.played++;h.forGoals+=s.home;h.against+=s.away;a.forGoals+=s.away;a.against+=s.home;
            if(s.home>s.away)h.points+=3;else if(s.home<s.away)a.points+=3;else{h.points++;a.points++;}
        }
        List<Standing> sorted=new ArrayList<>(table.values());sorted.sort(Comparator.comparingInt((Standing s)->s.points).reversed().thenComparing(Comparator.comparingInt(Standing::difference).reversed()).thenComparing(Comparator.comparingInt((Standing s)->s.forGoals).reversed()).thenComparing(s->s.name));return sorted;
    }
    static String render(List<String> names,List<Match> games,Map<Integer,Score> results){
        StringBuilder out=new StringBuilder("STANDINGS\nTeam                     P   Pts    GF    GA    GD\n");
        for(Standing s:standings(names,games,results))out.append(String.format("%-24s %2d %5d %5d %5d %5d%n",s.name,s.played,s.points,s.forGoals,s.against,s.difference()));
        out.append("\nFIXTURES\n");for(int i=0;i<games.size();i++){Match m=games.get(i);Score s=results.get(i);out.append(i+1).append(". R").append(m.round).append(" ").append(m.home).append(" vs ").append(m.away).append(s==null?" [unplayed]":" "+s.home+"–"+s.away).append('\n');}return out.toString();
    }
    static void save(Path path,List<String> names,Map<Integer,Score> scores)throws IOException{
        Properties p=new Properties();p.setProperty("teams",Integer.toString(names.size()));for(int i=0;i<names.size();i++)p.setProperty("team."+i,names.get(i));for(var e:scores.entrySet())p.setProperty("score."+e.getKey(),e.getValue().home+","+e.getValue().away);
        Path full=path.toAbsolutePath();Files.createDirectories(full.getParent());Path temp=Files.createTempFile(full.getParent(),"tournament-",".tmp");try{try(Writer w=Files.newBufferedWriter(temp)){p.store(w,"Tournament Studio");}
            try { Files.move(temp, full, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException unsupported) { Files.move(temp, full, StandardCopyOption.REPLACE_EXISTING); }
        }finally{Files.deleteIfExists(temp);}
    }
    static SavedTournament load(Path path) throws IOException {
        Properties data = new Properties();
        try (Reader reader = Files.newBufferedReader(path)) {
            data.load(reader);
        }
        int count = Integer.parseInt(data.getProperty("teams"));
        if (count < 2 || count > 32) throw new IllegalArgumentException("Invalid saved team count");
        List<String> teams = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String name = data.getProperty("team." + i);
            if (name == null) throw new IllegalArgumentException("Missing saved team");
            teams.add(name);
        }
        List<Match> matches = schedule(teams);
        Map<Integer, Score> savedScores = new HashMap<>();
        for (String key : data.stringPropertyNames()) {
            if (!key.startsWith("score.")) continue;
            int index = Integer.parseInt(key.substring(6));
            String[] values = data.getProperty(key).split(",", -1);
            if (values.length != 2 || savedScores.containsKey(index)) {
                throw new IllegalArgumentException("Invalid or duplicate saved score");
            }
            savedScores.put(index, new Score(Integer.parseInt(values[0]), Integer.parseInt(values[1])));
        }
        standings(teams, matches, savedScores);
        return new SavedTournament(teams, savedScores);
    }
    static void selfTest()throws Exception{
        for(int n=2;n<=9;n++){List<String> names=new ArrayList<>();for(int i=0;i<n;i++)names.add("Team "+i);var matches=schedule(names);if(matches.size()!=n*(n-1)/2)throw new AssertionError("wrong game count");Set<Set<String>> pairs=new HashSet<>();for(Match m:matches)if(!pairs.add(Set.of(m.home,m.away)))throw new AssertionError("duplicate pairing");for(int round=1;round<=n;round++){Set<String> played=new HashSet<>();for(Match m:matches)if(m.round==round&&(!played.add(m.home)||!played.add(m.away)))throw new AssertionError("team plays twice");}}
        var table=standings(List.of("A","B"),schedule(List.of("A","B")),Map.of(0,new Score(2,1)));if(!table.get(0).name.equals("A")||table.get(0).points!=3)throw new AssertionError();
        Path folder = Files.createTempDirectory("tournament-check-");
        Path store = folder.resolve("scores.properties");
        try {
            save(store, List.of("A", "B"), Map.of(0, new Score(2, 1)));
            if (!load(store).scores().equals(Map.of(0, new Score(2, 1)))) throw new AssertionError();
            Files.writeString(store, "teams=2\nteam.0=A\nteam.1=B\nscore.0=2,1,9\n");
            try {
                load(store);
                throw new AssertionError("Extra score field was accepted");
            } catch (IllegalArgumentException expected) {
                if (!expected.getMessage().contains("score")) throw expected;
            }
        } finally {
            Files.deleteIfExists(store);
            Files.deleteIfExists(folder);
        }
        System.out.println("Pairing, round uniqueness, standings and score storage passed");
    }
    static class Studio {
        List<String> names=List.of("Falcons","Otters","Foxes","Owls");List<Match> games=schedule(names);Map<Integer,Score> scores=new HashMap<>();
        final JFrame frame=new JFrame("Round-Robin Tournament Studio");final JTextArea output=new JTextArea();final JComboBox<String> picker=new JComboBox<>();final Path path;
        Studio(Path p)throws Exception{path=p;if(Files.exists(path)){SavedTournament loaded = load(path); names = loaded.teams(); games = schedule(names); scores = loaded.scores();}}
        void refresh(){picker.removeAllItems();for(int i=0;i<games.size();i++){Match m=games.get(i);picker.addItem((i+1)+". "+m.home+" vs "+m.away);}output.setText(render(names,games,scores));}
        void saveScore(int index, Score score) throws IOException {
            if (index < 0 || index >= games.size()) throw new IllegalArgumentException("Select a fixture");
            Map<Integer, Score> next = new HashMap<>(scores);
            if (score == null) next.remove(index);
            else next.put(index, score);
            standings(names, games, next);
            save(path, names, next);
            scores = next;
            refresh();
            picker.setSelectedIndex(index);
        }

        void replaceTeams(List<String> teams) throws IOException {
            List<Match> nextGames = schedule(teams);
            save(path, teams, Map.of());
            names = teams;
            games = nextGames;
            scores = new HashMap<>();
            refresh();
        }
        void show(){
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);frame.setSize(900,680);JPanel root=new JPanel(new BorderLayout(12,12));root.setBorder(BorderFactory.createEmptyBorder(20,20,20,20));frame.setContentPane(root);output.setEditable(false);output.setFont(new Font("Monospaced",0,14));root.add(new JScrollPane(output),BorderLayout.CENTER);
            JPanel controls=new JPanel();JTextField home=new JTextField("0",3),away=new JTextField("0",3);controls.add(picker);controls.add(home);controls.add(new JLabel(":"));controls.add(away);JButton result=new JButton("Record score"), clear=new JButton("Clear score");controls.add(result);controls.add(clear);root.add(controls,BorderLayout.SOUTH);
            picker.addActionListener(e -> {
                Score selected = scores.get(picker.getSelectedIndex());
                home.setText(selected == null ? "0" : Integer.toString(selected.home()));
                away.setText(selected == null ? "0" : Integer.toString(selected.away()));
                clear.setEnabled(selected != null);
            });
            result.addActionListener(e->{try{int h=Integer.parseInt(home.getText().strip()),a=Integer.parseInt(away.getText().strip());saveScore(picker.getSelectedIndex(),new Score(h,a));}catch(IOException error){JOptionPane.showMessageDialog(frame,"Save failed: "+error.getMessage());}catch(IllegalArgumentException error){JOptionPane.showMessageDialog(frame,"Select a match and enter scores from 0 to 999.");}});
            clear.addActionListener(e->{int index=picker.getSelectedIndex();if(!scores.containsKey(index))return;try{saveScore(index,null);}catch(IOException error){JOptionPane.showMessageDialog(frame,"Save failed: "+error.getMessage());}});
            JPanel top=new JPanel();JButton create=new JButton("New tournament"),export=new JButton("Export text");top.add(create);top.add(export);root.add(top,BorderLayout.NORTH);
            create.addActionListener(e->{String raw=JOptionPane.showInputDialog(frame,"Comma-separated team names (replaces current tournament):");if(raw==null)return;try{replaceTeams(Arrays.stream(raw.split(",",-1)).map(String::trim).toList());}catch(IOException error){JOptionPane.showMessageDialog(frame,"Save failed: "+error.getMessage());}catch(IllegalArgumentException error){JOptionPane.showMessageDialog(frame,error.getMessage());}});
            export.addActionListener(e->{JFileChooser chooser=new JFileChooser();if(chooser.showSaveDialog(frame)==JFileChooser.APPROVE_OPTION)try{Files.writeString(chooser.getSelectedFile().toPath(),output.getText());}catch(IOException error){JOptionPane.showMessageDialog(frame,error.getMessage());}});refresh();frame.setLocationRelativeTo(null);frame.setVisible(true);
        }
    }
    public static void main(String[]args)throws Exception{if(args.length>0&&args[0].equals("--self-test")){selfTest();return;}SwingUtilities.invokeLater(()->{try{new Studio(Path.of(args.length>0?args[0]:"tournament.properties")).show();}catch(Exception e){JOptionPane.showMessageDialog(null,"Cannot load tournament: "+e.getMessage());}});}
}
