package one.oth3r.directionhud;

import java.sql.Connection;
import java.sql.SQLException;

/** Refund only a write which definitely did not commit. The pending receipt covers ambiguous results. */
final class PaidWrite {
    private PaidWrite(){}
    static final class Uncertain extends RuntimeException {
        Uncertain(Throwable cause){super(cause);}
    }
    interface Sql<T>{T run(Connection c)throws SQLException;}
    static <T> T save(Connection connection,Sql<T> sql,java.util.function.Consumer<T> publish)throws SQLException{
        boolean committing=false;
        try(var c=connection){
            if(!c.getAutoCommit())throw new SQLException("Nested transaction");
            c.setAutoCommit(false);
            T result;
            try{
                result=sql.run(c);
            }catch(SQLException|RuntimeException|Error failure){
                try{c.rollback();c.setAutoCommit(true);}
                catch(SQLException|RuntimeException uncertain){failure.addSuppressed(uncertain);throw new Uncertain(failure);}
                throw failure;
            }
            committing=true;
            try{c.commit();}
            catch(SQLException|RuntimeException failure){
                try{c.rollback();c.setAutoCommit(true);}
                catch(SQLException|RuntimeException uncertain){failure.addSuppressed(uncertain);}
                throw failure;
            }
            c.setAutoCommit(true);
            publish.accept(result);
            return result;
        }catch(SQLException|RuntimeException failure){
            if(committing)throw new Uncertain(failure);
            throw failure;
        }
    }
}
