#!/usr/bin/perl
# Generates the Patchouli book rtm:guide (assets/rtm/patchouli_books/guide/<lang>/{categories,entries}) from the
# compact sources tools/guidebook/<lang>.txt. Usage (repo root): perl tools/guidebook/gen.pl
# Source format (UTF-8), one item per line, "#" comments, a trailing "\" continues a line:
#   @cat <id>|<sortnum>|<icon>|<name>|<description>
#   @entry <category>/<id>|<sortnum>|<icon>|<name>
#   T|<text>                        text page          TT|<title>|<text>   text page with a title
#   R|<recipe id>                   RTM workbench recipe page (template rtm:recipe55)
#   S|<recipe id>|<text>            smelting page      C|<recipe id>|<text>  crafting page
#   M|<multiblock id>|<name>|<text> multiblock page    P|<item>|<text>      spotlight page
# Every language must define the same entries (en_us is the fallback Patchouli lists from).
use strict;
use warnings;
use utf8;
use File::Path qw(make_path remove_tree);
binmode STDOUT, ':encoding(UTF-8)';

my $out = 'common/src/main/resources/assets/rtm/patchouli_books/guide';
my %ids;
for my $lang (qw(en_us zh_tw ja_jp zh_cn)) {
    my $src = "tools/guidebook/$lang.txt";
    open my $fh, '<:encoding(UTF-8)', $src or die "$src: $!";
    my @lines;
    my $buf = '';
    while (my $l = <$fh>) {
        $l =~ s/\r?\n$//;
        next if $buf eq '' && ($l =~ /^\s*#/ || $l =~ /^\s*$/);
        if ($l =~ s/\\$//) { $buf .= $l; next; }
        push @lines, $buf . $l;
        $buf = '';
    }
    close $fh;
    remove_tree("$out/$lang/categories", "$out/$lang/entries");
    my ($entry, @pages, %seen);
    my $flush = sub {
        return unless $entry;
        my ($path, $sort, $icon, $name) = @$entry;
        my ($cat) = split m{/}, $path;
        write_json("$out/$lang/entries/$path.json",
            "{\n  \"name\": " . js($name) . ",\n  \"icon\": " . js($icon) . ",\n  \"category\": " . js("rtm:$cat")
            . ",\n  \"sortnum\": $sort,\n  \"pages\": [\n" . join(",\n", @pages) . "\n  ]\n}\n");
        $seen{"entries/$path"} = 1;
        $entry = undef;
        @pages = ();
    };
    for my $l (@lines) {
        if ($l =~ /^\@cat (.*)$/) {
            $flush->();
            my ($id, $sort, $icon, $name, $desc) = split /\|/, $1, 5;
            write_json("$out/$lang/categories/$id.json",
                "{\n  \"name\": " . js($name) . ",\n  \"description\": " . js($desc) . ",\n  \"icon\": " . js($icon)
                . ",\n  \"sortnum\": $sort\n}\n");
            $seen{"categories/$id"} = 1;
        } elsif ($l =~ /^\@entry (.*)$/) {
            $flush->();
            $entry = [split /\|/, $1, 4];
        } else {
            my ($t, @a) = split /\|/, $l;
            die "$src: page outside an entry: $l" unless $entry;
            if ($t eq 'T') {
                push @pages, page(type => 'patchouli:text', text => join('|', @a));
            } elsif ($t eq 'TT') {
                push @pages, page(type => 'patchouli:text', title => $a[0], text => join('|', @a[1 .. $#a]));
            } elsif ($t eq 'R') {
                push @pages, page(type => 'rtm:recipe55', recipe => $a[0]);
            } elsif ($t eq 'S') {
                push @pages, page(type => 'patchouli:smelting', recipe => $a[0], text => $a[1] // '');
            } elsif ($t eq 'C') {
                push @pages, page(type => 'patchouli:crafting', recipe => $a[0], text => $a[1] // '');
            } elsif ($t eq 'M') {
                push @pages, page(type => 'patchouli:multiblock', multiblock_id => $a[0], name => $a[1], text => $a[2] // '');
            } elsif ($t eq 'P') {
                push @pages, page(type => 'patchouli:spotlight', item => $a[0], text => $a[1] // '');
            } else {
                die "$src: unknown line: $l";
            }
        }
    }
    $flush->();
    $ids{$lang} = \%seen;
    printf "%s: %d files\n", $lang, scalar keys %seen;
}
for my $lang (qw(zh_tw ja_jp zh_cn)) {
    for my $k (sort keys %{$ids{en_us}}) { warn "$lang lacks $k\n" unless $ids{$lang}{$k}; }
    for my $k (sort keys %{$ids{$lang}}) { warn "$lang has $k, en_us not\n" unless $ids{en_us}{$k}; }
}

sub page {
    my @kv = @_;
    my @parts;
    while (my ($k, $v) = splice @kv, 0, 2) { push @parts, js($k) . ": " . js($v); }
    return "    {" . join(", ", @parts) . "}";
}

sub js {
    my $s = shift;
    $s =~ s/\\/\\\\/g;
    $s =~ s/"/\\"/g;
    return "\"$s\"";
}

sub write_json {
    my ($file, $text) = @_;
    (my $dir = $file) =~ s{/[^/]+$}{};
    make_path($dir);
    open my $o, '>:encoding(UTF-8)', $file or die "$file: $!";
    print $o $text;
    close $o;
}
